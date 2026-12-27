-- NinoNime — Remote Config: izinkan sakelar `alqanime_enabled` dan `kusonime_enabled` di app_config.
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang) SETELAH nn-remote-config-alqanime.sql.
-- Hanya mengganti fungsi nn_config_set: selain `domains` dan `ad_hosts`, konci `alqanime_enabled`/`kusonime_enabled`
-- menerima nilai boolean (true/false) di app_config. Klien membaca sakelar ini lewat RemoteConfig.isEnabled.
-- Daftar sumbernya sama dengan nn-remote-config-alqanime.sql (termasuk `tap2play`); sumber 18+ tetap TIDAK boleh di sini.

create or replace function public.nn_config_set(p_key text, p_value jsonb)
returns void language plpgsql security definer set search_path = public as $$
declare k text; v jsonb;
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  if p_key = 'domains' then
    if jsonb_typeof(p_value) <> 'object' then raise exception 'domains harus objek.'; end if;
    for k, v in select * from jsonb_each(p_value) loop
      if k not in ('samehadaku','kuronime','anichin','animasu','idlix','moviebox','kisskh','vip','vip_series','nino3','nino4','alqanime','kusonime','tap2play') then raise exception 'Sumber tidak dikenal: %', k; end if;
      if jsonb_typeof(v) <> 'string' or (v #>> '{}') !~* '^https://[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+(:[0-9]+)?(/[^\s]*)?$' or (v #>> '{}') ~ '/$' then
        raise exception 'Domain % harus diawali https:// tanpa garis miring di akhir.', k;
      end if;
    end loop;
  elsif p_key = 'ad_hosts' then
    if jsonb_typeof(p_value) <> 'array' or jsonb_array_length(p_value) > 200 then raise exception 'ad_hosts harus larik (maks 200).'; end if;
    for v in select * from jsonb_array_elements(p_value) loop
      if jsonb_typeof(v) <> 'string' or (v #>> '{}') !~ '^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$' then raise exception 'Host iklan tidak valid.'; end if;
    end loop;
  elsif p_key in ('alqanime_enabled', 'kusonime_enabled') then
    if jsonb_typeof(p_value) <> 'boolean' then raise exception '% harus true atau false.', p_key; end if;
  else
    raise exception 'Kunci config tidak dikenal.';
  end if;
  insert into public.app_config (key, value) values (p_key, p_value)
  on conflict (key) do update set value = excluded.value;
end;
$$;
revoke all on function public.nn_config_set(text, jsonb) from public, anon;
grant execute on function public.nn_config_set(text, jsonb) to authenticated;
