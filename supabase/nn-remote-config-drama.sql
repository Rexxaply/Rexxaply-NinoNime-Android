-- NinoNime · Remote Config: izinkan IDLIX & MovieBox di app_config.domains (panel developer → tab Domain).
-- Jalankan SEKALI di Supabase SQL Editor (aman diulang) SETELAH nn-remote-config.sql. SUDAH DIJALANKAN di proyek ninokuu pada 2026-12-07.
-- Hanya mengganti fungsi nn_config_set: daftar kunci `domains` bertambah 'idlix' dan 'moviebox'. Sumber 18+ tetap TIDAK boleh di sini.
-- Tanpa ini, tombol Simpan di panel ditolak server ("Sumber tidak dikenal: idlix") sehingga seluruh simpanan domain gagal.

create or replace function public.nn_config_set(p_key text, p_value jsonb)
returns void language plpgsql security definer set search_path = public as $$
declare k text; v jsonb;
begin
  if not public.nn_is_admin() then raise exception 'Khusus admin.'; end if;
  if p_key = 'domains' then
    if jsonb_typeof(p_value) <> 'object' then raise exception 'domains harus objek.'; end if;
    for k, v in select * from jsonb_each(p_value) loop
      if k not in ('samehadaku','kuronime','anichin','animasu','idlix','moviebox') then raise exception 'Sumber tidak dikenal: %', k; end if;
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
