-- =====================================================================
-- NinoNime · Status "Tersambung" di Akun → Masuk di PC, dan tombol Putuskan.
-- Jalankan SESUDAH nn-pc-hubung.sql (aman diulang). Aplikasi lama tetap jalan: isi lama nn_pc_list tidak berubah, hanya bertambah.
--
--   nn_pc_put   sekarang mencatat sesi login komputernya (dari tokennya sendiri), supaya bisa diakhiri dari HP
--   nn_pc_list  + seen_at (terakhir dibuka); komputer yang sudah keluar dari akun tidak ikut lagi
--   nn_pc_out   HP memutuskan komputer: sambungannya dihapus dan sesi loginnya diakhiri
-- =====================================================================
alter table public.nn_pc_link add column if not exists session_id uuid;

create or replace function public.nn_pc_put(p_id text, p_name text, p_fp text, p_token text)
returns json language plpgsql security definer set search_path = public as $$
declare me uuid := auth.uid(); v_sid uuid := nullif(auth.jwt() ->> 'session_id', '')::uuid;
begin
  if me is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if coalesce(p_fp, '') !~ '^[0-9a-f]{64}$' or coalesce(p_token, '') !~ '^[0-9a-f]{64}$' or p_id is distinct from left(p_fp, 16) then
    return json_build_object('ok', false, 'error', 'Data komputer tidak sah.');
  end if;
  insert into public.nn_pc_link (user_id, id, name, fp, token, session_id)
    values (me, p_id, coalesce(nullif(left(regexp_replace(btrim(coalesce(p_name, '')), '[[:cntrl:]]', '', 'g'), 60), ''), 'PC'), p_fp, p_token, v_sid)
    on conflict (user_id, id) do update set name = excluded.name, fp = excluded.fp, token = excluded.token, session_id = excluded.session_id, seen_at = now();
  -- paling banyak 10 komputer per akun; yang paling lama tidak dipakai dibuang
  delete from public.nn_pc_link where user_id = me and id in (select id from public.nn_pc_link where user_id = me order by seen_at desc offset 10);
  return json_build_object('ok', true);
end;
$$;

-- session_id kosong = dicatat sebelum berkas ini dijalankan (terisi saat NinoNime di komputer itu dibuka lagi)
create or replace function public.nn_pc_list()
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(json_build_object('id', l.id, 'name', l.name, 'fp', l.fp, 'token', l.token, 'seen_at', l.seen_at) order by l.seen_at desc), '[]'::json)
  from public.nn_pc_link l
  where l.user_id = auth.uid() and (l.session_id is null or exists (select 1 from auth.sessions s where s.id = l.session_id and s.user_id = l.user_id));
$$;

-- → {ok, ended}; ended = sesi login komputer itu ikut diakhiri. Hanya komputer yang tercatat di akun sendiri, dan tidak pernah sesi pemanggilnya.
create or replace function public.nn_pc_out(p_id text)
returns json language plpgsql security definer set search_path = public as $$
declare me uuid := auth.uid(); v_sid uuid; n int := 0;
begin
  if me is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  delete from public.nn_pc_link where user_id = me and id = p_id returning session_id into v_sid;
  if not found then return json_build_object('ok', false, 'error', 'PC itu sudah tidak tersambung.'); end if;
  if v_sid is not null and v_sid::text is distinct from (auth.jwt() ->> 'session_id') then
    delete from auth.sessions where id = v_sid and user_id = me;
    get diagnostics n = row_count;
  end if;
  return json_build_object('ok', true, 'ended', n > 0);
end;
$$;

revoke all on function public.nn_pc_put(text, text, text, text), public.nn_pc_list(), public.nn_pc_out(text) from public, anon;
grant execute on function public.nn_pc_put(text, text, text, text), public.nn_pc_list(), public.nn_pc_out(text) to authenticated;
