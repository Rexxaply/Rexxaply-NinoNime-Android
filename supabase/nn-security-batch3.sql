-- NinoNime · Hardening hak akses (Batch 3 · L-1, L-2, L-3). Jalankan SEKALI di Supabase SQL Editor (aman diulang).
-- Tidak bergantung pada file Batch 3 lain; boleh dijalankan kapan saja. Semua fungsi di bawah hanya dipakai pengguna yang sudah masuk
-- (aplikasi mewajibkan login), jadi mencabut anon tidak mengubah perilaku aplikasi.

-- ---------- L-1: fungsi yang hanya untuk pengguna login ----------
-- "from public, anon": hak bisa datang dari PUBLIC (bawaan Postgres) maupun grant langsung ke anon; keduanya dicabut,
-- lalu authenticated diberi lagi secara eksplisit.
revoke all on function public.nn_wallet_get() from public, anon;
revoke all on function public.nn_frame_set(text) from public, anon;
revoke all on function public.nn_change_username(text) from public, anon;
revoke all on function public.nn_comment_list(bigint, integer, bigint, integer) from public, anon;
revoke all on function public.nn_comment_replies(bigint) from public, anon;

grant execute on function public.nn_wallet_get() to authenticated;
grant execute on function public.nn_frame_set(text) to authenticated;
grant execute on function public.nn_change_username(text) to authenticated;
grant execute on function public.nn_comment_list(bigint, integer, bigint, integer) to authenticated;
grant execute on function public.nn_comment_replies(bigint) to authenticated;

-- ---------- L-2: hak tabel berlebihan ----------
-- TRUNCATE, TRIGGER, REFERENCES tidak pernah dibutuhkan anon / authenticated (RLS tidak menjaga TRUNCATE).
-- Dicabut dari SEMUA tabel public.nn_* (termasuk tabel yang dibuat nanti bila file ini dijalankan ulang).
do $$
declare t record;
begin
  for t in
    select c.relname
    from pg_class c join pg_namespace n on n.oid = c.relnamespace
    where n.nspname = 'public' and c.relkind in ('r', 'p') and c.relname like 'nn\_%'
  loop
    execute format('revoke truncate, trigger, references on table public.%I from anon, authenticated', t.relname);
  end loop;
end $$;

-- ---------- L-3: search_path tetap pada fungsi pemicu ----------
-- Isi fungsi hanya memakai now(), jadi search_path kosong aman (fungsi bawaan pg_catalog tetap terjangkau).
alter function public.nn_app_config_touch() set search_path = '';
