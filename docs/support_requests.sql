-- MultiFlix TV support requests / feedback table.
-- Apply this in the Supabase project SQL editor before enabling the Settings forms.
-- Table stores the message and optional contact email; send/forward notifications to
-- mail.informacoes@gmail.com (or support@multiflix.com once the domain/mailbox exists)
-- through a Supabase Database Webhook or Edge Function with the verified sender.

create table if not exists public.support_requests (
    id uuid primary key default gen_random_uuid(),
    kind text not null check (kind in ('support', 'feedback')),
    message text not null check (char_length(message) between 1 and 4000),
    contact_email text check (contact_email is null or char_length(contact_email) <= 254),
    app_version text,
    created_at timestamptz not null default now()
);

alter table public.support_requests enable row level security;

-- Clients may only insert; nobody can read, change or delete rows with the public key.
revoke all on table public.support_requests from anon, authenticated;
grant insert on table public.support_requests to anon, authenticated;

drop policy if exists "support_requests_insert" on public.support_requests;
create policy "support_requests_insert"
    on public.support_requests
    for insert
    to anon, authenticated
    with check (
        kind in ('support', 'feedback')
        and char_length(message) between 1 and 4000
        and (contact_email is null or char_length(contact_email) <= 254)
    );
