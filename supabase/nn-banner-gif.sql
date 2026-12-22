-- Banner GIF disimpan di R2 (Worker stiker, kind=banner), bukan Supabase Storage → tanpa egress Supabase.
-- nn_set_banner menerima: jalur JPEG di bucket avatars (<uid>/banner_<waktu>.jpg) ATAU alamat GIF milik sendiri di R2.
create or replace function public.nn_set_banner(p_path text)
returns json language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); p text := nullif(btrim(coalesce(p_path, '')), '');
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if p is not null
     and p !~ ('^' || uid::text || '/banner_[0-9]+\.jpg$')
     and p !~ ('^https://stiker\.ninokuu\.site/g/' || uid::text || '/[0-9a-f-]{36}\.gif$') then
    return json_build_object('ok', false, 'error', 'Jalur banner tidak valid.');
  end if;
  if not exists (select 1 from public.nn_profiles where user_id = uid) then return json_build_object('ok', false, 'error', 'Buat username dulu di Edit Profil, lalu coba lagi.'); end if;
  update public.nn_profiles set banner_path = p where user_id = uid;
  return json_build_object('ok', true);
end;
$$;
