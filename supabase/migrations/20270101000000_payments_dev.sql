-- MultiFlix DEV payments (card via Stripe Checkout, crypto direct to ether.fi deposit addresses)
-- Test phase: prices in public.plans; no secrets stored here.

create extension if not exists pgcrypto;

-- 1) Payment rails / methods the client may offer.
create table if not exists public.payment_methods (
    code text primary key,
    kind text not null check (kind in ('card', 'crypto')),
    label text not null,
    currency text not null,
    active boolean not null default false,
    sort integer not null default 0,
    provider text,
    asset text,
    network text,
    address text,
    token_contract text,
    token_decimals integer,
    min_amount_cents integer not null default 0,
    config jsonb not null default '{}'::jsonb,
    updated_at timestamptz not null default now()
);

insert into public.payment_methods(code, kind, label, currency, active, sort, provider, asset, network, address, token_contract, token_decimals, min_amount_cents)
values
 ('card_stripe', 'card', 'Cartão (Visa/Mastercard)', 'EUR', false, 10, 'stripe', null, null, null, null, null, 50),
 ('crypto_base_usdc', 'crypto', 'USDC · Base', 'USD', true, 20, 'etherfi', 'USDC', 'base', '0x0D312ceF2AE749C408d003eAd377EF16793AC107', '0x833589fCD6eDb6E08f4c7C32D4f71b54bdA02913', 6, 300),
 ('crypto_sol_usdc', 'crypto', 'USDC · Solana', 'USD', true, 30, 'etherfi', 'USDC', 'solana', 'P9FJbwrq3YwvfQR28SxDewUxtNewKgZtPG3sQad3taZ', 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v', 6, 500),
 ('crypto_base_usdt', 'crypto', 'USDT · Base', 'USD', true, 40, 'etherfi', 'USDT', 'base', '0xc69c4fe83e798ff2d077b249cf084c123b29eabd', '0xfde4C96c8593536E31F229EA8f37b2ADa2699bb2', 6, 50)
on conflict (code) do nothing;

alter table public.payment_methods enable row level security;
grant select on public.payment_methods to anon, authenticated;
drop policy if exists "payment_methods readable" on public.payment_methods;
create policy "payment_methods readable" on public.payment_methods for select using (active = true);

-- 2) Extra columns on payments (existing table).
alter table public.payments add column if not exists plan_code text;
alter table public.payments add column if not exists order_note text;
alter table public.payments add column if not exists expires_at timestamptz;
alter table public.payments add column if not exists address text;
alter table public.payments add column if not exists rail text;
alter table public.payments add column if not exists amount_usd_cents integer;
alter table public.payments add column if not exists checkout_url text;
alter table public.payments add column if not exists fx_rate numeric;
create index if not exists payments_user_created_idx on public.payments(user_id, created_at desc);
create index if not exists payments_status_idx on public.payments(status) where status in ('created','pending','awaiting_payment');
drop index if exists public.payments_crypto_amount_unique;
create unique index if not exists payments_crypto_amount_unique on public.payments(rail, crypto_amount) where rail like 'crypto_%' and status in ('pending','expired');

-- 2b) Crypto deposit accounts discovered by the watcher (Solana SPL token accounts).
create table if not exists public.crypto_accounts (
    id bigint generated always as identity primary key,
    rail text not null,
    address text not null,
    label text,
    active boolean not null default true,
    created_at timestamptz not null default now(),
    unique (rail, address)
);
alter table public.crypto_accounts enable row level security;
grant select, insert, update on public.crypto_accounts to service_role;

-- 3) Crypto watcher cursor (server only).
create table if not exists public.crypto_watch (
    rail text primary key,
    last_block bigint,
    last_slot bigint,
    last_signature text,
    last_error text,
    updated_at timestamptz not null default now()
);
alter table public.crypto_watch enable row level security;

-- 4) Public plans view with USD estimate (EUR->USD via fx_rates when present).
create table if not exists public.fx_rates (
    id bigint generated always as identity primary key,
    base text not null default 'EUR',
    quote text not null default 'USD',
    rate numeric not null,
    fetched_at timestamptz not null default now()
);
alter table public.fx_rates enable row level security;
grant select on public.plans to anon, authenticated;

-- 5) Create a pending payment order for the signed-in user.
create or replace function public.payment_create(
    p_method text,
    p_plan_code text,
    p_currency text default 'EUR'
) returns jsonb
language plpgsql
security definer
set search_path to 'public', 'extensions', 'auth'
as $function$
declare
    v_uid uuid := auth.uid();
    v_plan public.plans%rowtype;
    v_method public.payment_methods%rowtype;
    v_price_cents integer;
    v_usd_rate numeric := 1.10;
    v_usd_cents integer;
    v_crypto_amount numeric;
    v_crypto_suffix integer;
    v_order_note text;
    v_expires timestamptz := now() + interval '30 minutes';
    v_pay public.payments%rowtype;
    v_ccy text;
begin
    if v_uid is null then raise exception 'not_authenticated' using errcode = '28000'; end if;
    select * into v_plan from public.plans where code = p_plan_code and active = true;
    if not found then raise exception 'plan_not_found' using errcode = 'P0002'; end if;
    select * into v_method from public.payment_methods where code = p_method and active = true;
    if not found then raise exception 'method_not_available' using errcode = 'P0002'; end if;

    v_ccy := upper(coalesce(p_currency, 'EUR'));
    v_price_cents := case when v_ccy = 'BRL' then v_plan.price_brl_cents else v_plan.price_eur_cents end;
    if v_price_cents is null or v_price_cents <= 0 then raise exception 'plan_price_missing' using errcode = 'P0001'; end if;
    if v_price_cents < v_method.min_amount_cents then raise exception 'amount_below_minimum' using errcode = 'P0001'; end if;

    -- EUR->USD rate for crypto pricing (test phase: latest stored or 1.10 fallback).
    -- Crypto is always quoted from the EUR plan price (card rail charges EUR).
    select rate into v_usd_rate from public.fx_rates where base = 'EUR' and quote = 'USD' order by fetched_at desc limit 1;
    if v_usd_rate is null then v_usd_rate := 1.10; end if;
    v_usd_cents := round(coalesce(v_plan.price_eur_cents, v_price_cents) * v_usd_rate);

    if v_method.kind = 'crypto' then
        v_crypto_amount := round((v_usd_cents::numeric / 100.0), 2);
        v_order_note := 'MF-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 12));
        -- retry on unique collision
        for i in 1..10 loop
            begin
                insert into public.payments(user_id, psp, psp_id, method, amount_cents, currency, status, plan_code,
                    order_note, expires_at, address, rail, amount_usd_cents, crypto_amount, crypto_asset, crypto_network, fx_rate)
                values (v_uid, 'etherfi', v_order_note, v_method.code, v_price_cents, v_ccy, 'pending', v_plan.code,
                    v_order_note, v_expires, coalesce(v_method.address, ''),
                    v_method.code, v_usd_cents, v_crypto_amount, v_method.asset, v_method.network, v_usd_rate)
                returning * into v_pay;
                exit;
            exception when unique_violation then
                v_crypto_amount := v_crypto_amount + 0.01;
            end;
        end loop;
    else
        insert into public.payments(user_id, psp, psp_id, method, amount_cents, currency, status, plan_code,
            order_note, expires_at, rail, amount_usd_cents, fx_rate)
        values (v_uid, coalesce(v_method.provider, 'card'), gen_random_uuid()::text, v_method.code, v_price_cents, v_ccy, 'created', v_plan.code,
            null, v_expires, v_method.code, v_usd_cents, v_usd_rate)
        returning * into v_pay;
    end if;

    return jsonb_build_object(
        'payment_id', v_pay.id,
        'status', v_pay.status,
        'method', v_pay.method,
        'rail', v_pay.rail,
        'plan_code', v_pay.plan_code,
        'amount_cents', v_pay.amount_cents,
        'currency', v_pay.currency,
        'amount_usd_cents', v_pay.amount_usd_cents,
        'crypto_amount', v_pay.crypto_amount,
        'crypto_asset', v_pay.crypto_asset,
        'crypto_network', v_pay.crypto_network,
        'address', v_pay.address,
        'order_note', v_pay.order_note,
        'expires_at', v_pay.expires_at,
        'fx_rate', v_pay.fx_rate
    );
end;
$function$;

-- 6) Status polling for the order screen.
create or replace function public.payment_status(p_payment_id uuid) returns jsonb
language plpgsql security definer set search_path to 'public', 'auth'
as $function$
declare v_pay public.payments%rowtype;
begin
    select * into v_pay from public.payments where id = p_payment_id;
    if not found then raise exception 'payment_not_found' using errcode = 'P0002'; end if;
    if v_pay.user_id is distinct from auth.uid() and not exists (select 1 from public.app_admins a where a.user_id = auth.uid()) then
        raise exception 'not_authorized' using errcode = '28000';
    end if;
    return jsonb_build_object(
        'payment_id', v_pay.id, 'status', v_pay.status, 'method', v_pay.method, 'rail', v_pay.rail,
        'plan_code', v_pay.plan_code, 'amount_cents', v_pay.amount_cents, 'currency', v_pay.currency,
        'crypto_amount', v_pay.crypto_amount, 'crypto_asset', v_pay.crypto_asset, 'crypto_network', v_pay.crypto_network,
        'address', v_pay.address, 'order_note', v_pay.order_note, 'expires_at', v_pay.expires_at,
        'tx_hash', v_pay.tx_hash, 'created_at', v_pay.created_at, 'paid_at', v_pay.paid_at
    );
end;
$function$;

-- 7) Cancel/close own pending order (for the TV "Cancelar" button).
create or replace function public.payment_cancel(p_payment_id uuid) returns jsonb
language plpgsql security definer set search_path to 'public', 'auth'
as $function$
declare v_pay public.payments%rowtype;
begin
    select * into v_pay from public.payments where id = p_payment_id for update;
    if not found then raise exception 'payment_not_found'; end if;
    if v_pay.user_id is distinct from auth.uid() then raise exception 'not_authorized'; end if;
    if v_pay.status in ('created','pending','awaiting_payment') then
        update public.payments set status = 'canceled' where id = p_payment_id;
        v_pay.status := 'canceled';
    end if;
    return jsonb_build_object('payment_id', v_pay.id, 'status', v_pay.status);
end;
$function$;

-- 8) Fulfil a payment: idempotent subscription extension (server / webhook / watcher only).
create or replace function public.payment_fulfill(
    p_payment_id uuid,
    p_tx_hash text default null,
    p_psp_id text default null,
    p_crypto_amount numeric default null
) returns jsonb
language plpgsql security definer set search_path to 'public', 'extensions', 'auth'
as $function$
declare
    v_pay public.payments%rowtype;
    v_plan public.plans%rowtype;
    v_now timestamptz := now();
    v_start timestamptz;
    v_end timestamptz;
    v_subij uuid;
begin
    select * into v_pay from public.payments where id = p_payment_id for update;
    if not found then raise exception 'payment_not_found'; end if;
    if v_pay.status = 'paid' then
        return jsonb_build_object('payment_id', v_pay.id, 'status', 'paid', 'already_paid', true, 'subscription_id', v_pay.subscription_id);
    end if;
    select * into v_plan from public.plans where code = v_pay.plan_code;
    if not found then raise exception 'plan_not_found'; end if;
    -- extend from the latest active subscription end, if any
    select max(expires_at) into v_start from public.subscriptions
      where user_id = v_pay.user_id and status = 'active' and expires_at is not null and expires_at > v_now;
    if v_start is null then v_start := v_now; end if;
    v_end := v_start + make_interval(days => v_plan.duration_days);
    insert into public.subscriptions(user_id, plan_code, status, starts_at, expires_at, source)
    values (v_pay.user_id, v_plan.code, 'active', v_start, v_end, 'payment:' || v_pay.id::text)
    returning id into v_subij;
    update public.payments set status = 'paid', paid_at = v_now, subscription_id = v_subij,
        tx_hash = coalesce(p_tx_hash, tx_hash), psp_id = coalesce(p_psp_id, psp_id),
        crypto_amount = coalesce(p_crypto_amount, crypto_amount)
      where id = p_payment_id;
    return jsonb_build_object('payment_id', v_pay.id, 'status', 'paid', 'subscription_id', v_subij, 'expires_at', v_end);
end;
$function$;

-- Only service_role may call fulfil/crypto match directly (RPCs above are security definer and check auth.uid()).
revoke all on function public.payment_fulfill(uuid, text, text, numeric) from public, anon, authenticated;
grant execute on function public.payment_create(text, text, text) to authenticated;
grant execute on function public.payment_status(uuid) to authenticated;
grant execute on function public.payment_cancel(uuid) to authenticated;
grant execute on function public.payment_fulfill(uuid, text, text, numeric) to service_role;

-- 9) Test-phase prices (2027-01-01): EUR 2.99 / 19.99, BRL 14.90 / 99.90.
update public.plans set price_eur_cents = 299, price_brl_cents = 1490, updated_at = now() where code = 'dev_monthly';
update public.plans set price_eur_cents = 1999, price_brl_cents = 9990, updated_at = now() where code = 'dev_yearly';

-- 10) Seed the current EUR->USD rate (Frankfurter 2026-12-31).
insert into public.fx_rates(base, quote, rate, fetched_at)
select 'EUR', 'USD', 1.0585, now()
where not exists (select 1 from public.fx_rates where base = 'EUR' and quote = 'USD');
