-- MultiFlix DEV: one active device per account (item 33).
-- Run once in the DEV Supabase project (mkcyzocumhybzliaepby) SQL editor.
-- Safe to run repeatedly.

create table if not exists public.account_active_devices (
    user_id uuid primary key references auth.users(id) on delete cascade,
    device_hash text not null,
    device_name text,
    claimed_at timestamptz not null default now(),
    last_seen_at timestamptz not null default now()
);

alter table public.account_active_devices enable row level security;
revoke all on table public.account_active_devices from anon, authenticated;

create or replace function public.device_session_claim(
    p_device_id text,
    p_device_name text default null,
    p_takeover boolean default false
) returns jsonb
language plpgsql
security definer
set search_path = public, auth
as $$
declare
    v_uid uuid := auth.uid();
    v_hash text;
    v_row public.account_active_devices%rowtype;
begin
    if v_uid is null then
        return jsonb_build_object('active', false, 'blocked', false, 'reason', 'anonymous');
    end if;
    if p_device_id is null or length(trim(p_device_id)) < 6 then
        return jsonb_build_object('active', false, 'blocked', false, 'reason', 'invalid_device');
    end if;

    v_hash := encode(sha256(convert_to(p_device_id, 'UTF8')), 'hex');

    select * into v_row
    from public.account_active_devices
    where user_id = v_uid;

    if not found then
        insert into public.account_active_devices(user_id, device_hash, device_name)
        values (v_uid, v_hash, left(coalesce(nullif(trim(p_device_name), ''), 'TV'), 120));
        return jsonb_build_object('active', true, 'blocked', false);
    end if;

    if v_row.device_hash = v_hash or coalesce(p_takeover, false) then
        update public.account_active_devices
        set device_hash = v_hash,
            device_name = left(coalesce(nullif(trim(p_device_name), ''), v_row.device_name, 'TV'), 120),
            claimed_at = case when v_row.device_hash = v_hash then v_row.claimed_at else now() end,
            last_seen_at = now()
        where user_id = v_uid;
        return jsonb_build_object('active', true, 'blocked', false);
    end if;

    return jsonb_build_object(
        'active', false,
        'blocked', true,
        'active_device_name', v_row.device_name,
        'claimed_at', v_row.claimed_at
    );
end;
$$;

revoke all on function public.device_session_claim(text, text, boolean) from public, anon;
grant execute on function public.device_session_claim(text, text, boolean) to authenticated;

create or replace function public.device_session_release(
    p_device_id text
) returns jsonb
language plpgsql
security definer
set search_path = public, auth
as $$
declare
    v_uid uuid := auth.uid();
    v_hash text;
begin
    if v_uid is null then
        return jsonb_build_object('released', false);
    end if;
    if p_device_id is null then
        return jsonb_build_object('released', false);
    end if;
    v_hash := encode(sha256(convert_to(p_device_id, 'UTF8')), 'hex');
    delete from public.account_active_devices
    where user_id = v_uid and device_hash = v_hash;
    return jsonb_build_object('released', found);
end;
$$;

revoke all on function public.device_session_release(text) from public, anon;
grant execute on function public.device_session_release(text) to authenticated;

-- Admin inspection / reset:
-- select * from public.account_active_devices;
-- delete from public.account_active_devices where user_id = '<user-uuid>';
