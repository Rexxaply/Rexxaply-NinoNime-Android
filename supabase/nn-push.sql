-- Notifikasi push (FCM): menyimpan token perangkat tiap akun. Jalankan sesudah nn-social.sql.
-- Pengiriman: Rexxa Bot (lib/ninonime-episode.js) membaca nn_notifications yang belum terkirim lalu mengirim FCM.
-- Semua yang masuk ke nn_notifications (episode baru, balasan, pengumuman, dst.) otomatis menjadi push.

create table if not exists public.nn_push_tokens (
  token      text primary key,
  user_id    uuid not null references auth.users (id) on delete cascade,
  updated_at timestamptz not null default now()
);
create index if not exists nn_push_tokens_user_idx on public.nn_push_tokens (user_id);
alter table public.nn_push_tokens enable row level security;
-- tanpa policy: aplikasi hanya lewat fungsi di bawah; bot memakai fungsi nn_bot_* (nn-bot-notif.sql)

-- satu perangkat = satu token; berpindah akun → token pindah ke akun yang sedang masuk
create or replace function public.nn_push_register(p_token text)
returns void language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null or coalesce(length(p_token), 0) < 20 or length(p_token) > 1024 then return; end if;
  insert into public.nn_push_tokens (token, user_id) values (p_token, auth.uid())
  on conflict (token) do update set user_id = excluded.user_id, updated_at = now();
  -- batasi 10 perangkat per akun (yang terlama dibuang)
  delete from public.nn_push_tokens t where t.user_id = auth.uid() and t.token in (
    select token from public.nn_push_tokens where user_id = auth.uid() order by updated_at desc offset 10);
end;
$$;

create or replace function public.nn_push_unregister(p_token text)
returns void language sql security definer set search_path = public as $$
  delete from public.nn_push_tokens where token = p_token and user_id = auth.uid();
$$;

revoke all on function public.nn_push_register(text), public.nn_push_unregister(text) from public;
grant execute on function public.nn_push_register(text), public.nn_push_unregister(text) to authenticated;
