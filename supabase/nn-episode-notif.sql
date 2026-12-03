-- Notifikasi episode baru (seperti chapter baru di Ninokuu): cron tiap 15 menit memeriksa anime yang loncengnya menyala.
-- Jalankan sesudah nn-social.sql dan nn-push.sql. Fungsi: supabase/functions/nn-cron.
-- Alur: nn-cron menghitung episode terbaru dari jadwal siaran (rumus yang sama dengan aplikasi) → bila ada yang baru, memanggil
-- nn_notify_episode() → baris masuk nn_notifications → Database Webhook → nn-push mengirim FCM ke HP.

create table if not exists public.nn_ep_notified (
  anime_id   bigint primary key,
  episode    int  not null default 0,        -- episode terakhir yang sudah dinotifikasikan
  first_from text,                           -- cache jadwal dari Jikan: tanggal mulai tayang, hari & jam siaran (JST), total episode
  bday       text,
  btime      text,
  total      int,
  detail_at  timestamptz,
  checked_at timestamptz not null default now()
);
alter table public.nn_ep_notified enable row level security;
-- tanpa policy: hanya service_role (Edge Function) yang memakainya

-- hanya server yang boleh memicu notifikasi episode
revoke all on function public.nn_notify_episode(bigint, int, text, text) from public, anon, authenticated;
grant execute on function public.nn_notify_episode(bigint, int, text, text) to service_role;
