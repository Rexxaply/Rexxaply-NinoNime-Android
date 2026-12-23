-- =====================================================================
-- NinoNime · HP dan NinoNime Desktop dengan akun yang sama saling mengenal tanpa kode.
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang). Tanpa ini semuanya tetap jalan, hanya HP dipasangkan dengan kode 6 angka.
--
--   Desktop  nn_pc_put   → menitipkan sidik jari sertifikat dan kunci komputernya
--   HP       nn_pc_list  → mengambil daftar komputer milik akunnya sendiri
--   Desktop  nn_pc_drop  → menarik kembali (tombol Lepaskan)
-- Kuncinya hanya dipakai di jaringan rumah: server ini tidak bisa mengendalikan komputer mana pun, dan akun lain tidak bisa membacanya.
-- =====================================================================
create table if not exists public.nn_pc_link (
  user_id uuid not null references auth.users (id) on delete cascade,
  id text not null check (id ~ '^[0-9a-f]{16}$'),
  name text not null,
  fp text not null check (fp ~ '^[0-9a-f]{64}$'),
  token text not null check (token ~ '^[0-9a-f]{64}$'),
  seen_at timestamptz not null default now(),
  primary key (user_id, id)
);
alter table public.nn_pc_link enable row level security;              -- tanpa policy: hanya lewat fungsi di bawah
revoke all on table public.nn_pc_link from anon, authenticated;

create or replace function public.nn_pc_put(p_id text, p_name text, p_fp text, p_token text)
returns json language plpgsql security definer set search_path = public as $$
declare me uuid := auth.uid();
begin
  if me is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if coalesce(p_fp, '') !~ '^[0-9a-f]{64}$' or coalesce(p_token, '') !~ '^[0-9a-f]{64}$' or p_id is distinct from left(p_fp, 16) then
    return json_build_object('ok', false, 'error', 'Data komputer tidak sah.');
  end if;
  insert into public.nn_pc_link (user_id, id, name, fp, token)
    values (me, p_id, coalesce(nullif(left(regexp_replace(btrim(coalesce(p_name, '')), '[[:cntrl:]]', '', 'g'), 60), ''), 'PC'), p_fp, p_token)
    on conflict (user_id, id) do update set name = excluded.name, fp = excluded.fp, token = excluded.token, seen_at = now();
  -- paling banyak 10 komputer per akun; yang paling lama tidak dipakai dibuang
  delete from public.nn_pc_link where user_id = me and id in (select id from public.nn_pc_link where user_id = me order by seen_at desc offset 10);
  return json_build_object('ok', true);
end;
$$;

create or replace function public.nn_pc_list()
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(json_build_object('id', id, 'name', name, 'fp', fp, 'token', token) order by seen_at desc), '[]'::json) from public.nn_pc_link where user_id = auth.uid();
$$;

create or replace function public.nn_pc_drop(p_id text)
returns json language plpgsql security definer set search_path = public as $$
begin
  delete from public.nn_pc_link where user_id = auth.uid() and id = p_id;
  return json_build_object('ok', true);
end;
$$;

revoke all on function public.nn_pc_put(text, text, text, text), public.nn_pc_list(), public.nn_pc_drop(text) from public, anon;
grant execute on function public.nn_pc_put(text, text, text, text), public.nn_pc_list(), public.nn_pc_drop(text) to authenticated;
