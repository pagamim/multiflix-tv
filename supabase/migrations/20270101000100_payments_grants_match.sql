-- MultiFlix DEV payments: service_role grants, crypto matching, expiry, status with checkout_url.

-- service_role table privileges (RLS still bypassed for service_role as in Supabase default)
grant usage on schema public to service_role;
grant select, insert, update, delete on public.payments to service_role;
grant select, insert, update on public.subscriptions to service_role;
grant select on public.payment_methods to service_role;
grant select on public.plans to service_role;
grant select, insert, update, delete on public.crypto_watch to service_role;
grant select, insert, update on public.webhook_events to service_role;
grant select, insert on public.fx_rates to service_role;
grant usage, select on all sequences in schema public to service_role;
grant execute on function public.payment_fulfill(uuid, text, text, numeric) to service_role;

-- payment_status now returns checkout_url and is resilient to missing optional columns.
create or replace function public.payment_status(p_payment_id uuid) returns jsonb
language plpgsql security definer set search_path to 'public', 'auth'
as $function$
declare v_pay public.payments%rowtype;
begin
    select * into v_pay from public.payments where id = p_payment_id;
    if not found then raise exception 'payment_not_found' using errcode = 'P0002'; end if;
    if v_pay.user_id is distinct from auth.uid()
       and not exists (select 1 from public.app_admins a where a.user_id = auth.uid()) then
        raise exception 'not_authorized' using errcode = '28000';
    end if;
    return jsonb_build_object(
        'payment_id', v_pay.id, 'status', v_pay.status, 'method', v_pay.method, 'rail', v_pay.rail,
        'plan_code', v_pay.plan_code, 'amount_cents', v_pay.amount_cents, 'currency', v_pay.currency,
        'amount_usd_cents', v_pay.amount_usd_cents,
        'crypto_amount', v_pay.crypto_amount, 'crypto_asset', v_pay.crypto_asset, 'crypto_network', v_pay.crypto_network,
        'address', v_pay.address, 'order_note', v_pay.order_note, 'expires_at', v_pay.expires_at,
        'checkout_url', v_pay.checkout_url,
        'tx_hash', v_pay.tx_hash, 'created_at', v_pay.created_at, 'paid_at', v_pay.paid_at
    );
end;
$function$;
grant execute on function public.payment_status(uuid) to authenticated;

-- Expire stale pending orders (called by the watcher function before matching).
create or replace function public.payment_expire_stale() returns integer
language plpgsql security definer set search_path to 'public'
as $function$
declare v_n integer;
begin
    update public.payments
       set status = 'expired'
     where status = 'pending' and expires_at is not null and expires_at < now();
    get diagnostics v_n = row_count;
    return v_n;
end;
$function$;
revoke all on function public.payment_expire_stale() from public, anon, authenticated;
grant execute on function public.payment_expire_stale() to service_role;

-- Match an incoming crypto transfer to a pending (or recently expired) order.
-- Returns the fulfilled payment json or null when nothing matches.
create or replace function public.payment_match_crypto(
    p_rail text,
    p_amount numeric,
    p_tx_hash text,
    p_from text default null
) returns jsonb
language plpgsql security definer set search_path to 'public', 'extensions'
as $function$
declare
    v_pay public.payments%rowtype;
    v_result jsonb;
begin
    if p_tx_hash is null or length(trim(p_tx_hash)) < 8 then
        return null;
    end if;
    -- Idempotency: same tx hash already recorded on a paid payment.
    if exists (select 1 from public.payments where tx_hash = p_tx_hash and status = 'paid') then
        return jsonb_build_object('already_recorded', true);
    end if;
    select * into v_pay from public.payments
      where rail = p_rail
        and status in ('pending', 'expired')
        and created_at > now() - interval '48 hours'
        and p_amount > 0
        and p_amount >= crypto_amount * (1 - 0.004) - 0.000001
        and p_amount <= crypto_amount + 0.000001
      order by abs(crypto_amount - p_amount) asc
      limit 1
      for update;
    if not found then
        return null;
    end if;
    -- Record the exact matched rail amount (not the nominal order amount).
    update public.payments set crypto_amount = v_pay.crypto_amount where id = v_pay.id;
    v_result := public.payment_fulfill(v_pay.id, p_tx_hash, null, p_amount);
    return v_result || jsonb_build_object('order_note', v_pay.order_note, 'rail', v_pay.rail, 'matched_amount', p_amount, 'from', p_from);
end;
$function$;
revoke all on function public.payment_match_crypto(text, numeric, text, text) from public, anon, authenticated;
grant execute on function public.payment_match_crypto(text, numeric, text, text) to service_role;

-- Deduplicated provider webhook event insert (returns true when it is new).
create or replace function public.webhook_event_claim(p_psp text, p_event_id text, p_payload_hash text)
returns boolean
language plpgsql security definer set search_path to 'public'
as $function$
begin
    insert into public.webhook_events(psp, event_id, payload_hash)
    values (p_psp, p_event_id, p_payload_hash)
    on conflict (psp, event_id) do nothing;
    return found;
end;
$function$;
revoke all on function public.webhook_event_claim(text, text, text) from public, anon, authenticated;
grant execute on function public.webhook_event_claim(text, text, text) to service_role;

-- Result of one watcher tick (used by the cron function).
create or replace function public.payment_watch_result(
    p_rail text, p_block bigint default null, p_slot bigint default null,
    p_signature text default null, p_error text default null, p_expired integer default null
) returns void
language plpgsql security definer set search_path to 'public'
as $function$
begin
    insert into public.crypto_watch(rail, last_block, last_slot, last_signature, last_error, updated_at)
    values (p_rail, p_block, p_slot, p_signature, p_error, now())
    on conflict (rail) do update set
        last_block = coalesce(excluded.last_block, public.crypto_watch.last_block),
        last_slot = coalesce(excluded.last_slot, public.crypto_watch.last_slot),
        last_signature = coalesce(excluded.last_signature, public.crypto_watch.last_signature),
        last_error = excluded.last_error,
        updated_at = now();
end;
$function$;
revoke all on function public.payment_watch_result(text, bigint, bigint, text, text, integer) from public, anon, authenticated;
grant execute on function public.payment_watch_result(text, bigint, bigint, text, text, integer) to service_role;
