-- NinoNime · Tahap 3.5c: Remote Config (domain sumber & host iklan tambahan)
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang). Butuh public.nn_is_admin() (dari skema Ninokuu/nn-social.sql).
-- Dibaca semua klien (anon & login); ditulis HANYA admin/developer (nn_is_admin()).

create table if not exists public.app_config (
  key        text primary key,
  value      jsonb not null,
  updated_at timestamptz not null default now()
);

create or replace function public.nn_app_config_touch() returns trigger language plpgsql set search_path = '' as $$
begin new.updated_at := now(); return new; end;
$$;
drop trigger if exists app_config_touch on public.app_config;
create trigger app_config_touch before update on public.app_config for each row execute function public.nn_app_config_touch();

-- seed awal (tidak menimpa nilai yang sudah diubah lewat panel)
insert into public.app_config (key, value) values
  ('domains', '{"samehadaku":"https://v2.samehadaku.how","kuronime":"https://kuronime.sbs","anichin":"https://anichin.moe","animasu":"https://animasu.love"}'::jsonb),
  ('ad_hosts', '[]'::jsonb)
on conflict (key) do nothing;

-- RLS ketat
alter table public.app_config enable row level security;
drop policy if exists app_config_read   on public.app_config;
drop policy if exists app_config_insert on public.app_config;
drop policy if exists app_config_update on public.app_config;
drop policy if exists app_config_delete on public.app_config;
create policy app_config_read   on public.app_config for select to anon, authenticated using (true);
create policy app_config_insert on public.app_config for insert to authenticated with check (public.nn_is_admin());
create policy app_config_update on public.app_config for update to authenticated using (public.nn_is_admin()) with check (public.nn_is_admin());
create policy app_config_delete on public.app_config for delete to authenticated using (public.nn_is_admin());

revoke all on public.app_config from anon, authenticated;
grant select on public.app_config to anon, authenticated;
grant insert, update, delete on public.app_config to authenticated;   -- tetap dibatasi policy admin di atas

-- Tulis dari aplikasi: hanya admin, hanya dua kunci, nilai divalidasi (https, nama host wajar). Sumber 18+ tidak bisa diatur di sini.
create or replace function public.nn_config_set(p_key text, p_value jsonb)
returns void language plpgsql security definer set search_path = public as $$
declare k text; v jsonb;
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  if p_key = 'domains' then
    if jsonb_typeof(p_value) <> 'object' then raise exception 'domains harus objek.'; end if;
    for k, v in select * from jsonb_each(p_value) loop
      if k not in ('samehadaku','kuronime','anichin','animasu') then raise exception 'Sumber tidak dikenal: %', k; end if;
      if jsonb_typeof(v) <> 'string' or (v #>> '{}') !~* '^https://[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+(:[0-9]+)?(/[^\s]*)?$' or (v #>> '{}') ~ '/$' then
        raise exception 'Domain % harus diawali https:// tanpa garis miring di akhir.', k;
      end if;
    end loop;
  elsif p_key = 'ad_hosts' then
    if jsonb_typeof(p_value) <> 'array' or jsonb_array_length(p_value) > 200 then raise exception 'ad_hosts harus larik (maks 200).'; end if;
    for v in select * from jsonb_array_elements(p_value) loop
      if jsonb_typeof(v) <> 'string' or (v #>> '{}') !~ '^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$' then raise exception 'Host iklan tidak valid.'; end if;
    end loop;
  else
    raise exception 'Kunci config tidak dikenal.';
  end if;
  insert into public.app_config (key, value) values (p_key, p_value)
  on conflict (key) do update set value = excluded.value;
end;
$$;
revoke all on function public.nn_config_set(text, jsonb) from public, anon;
grant execute on function public.nn_config_set(text, jsonb) to authenticated;
