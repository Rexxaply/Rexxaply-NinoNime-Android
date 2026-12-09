-- Avatar GIF disimpan di R2 (Worker stiker, kind=avatar). Penjaga avatar_path kini menerima juga alamat R2 milik sendiri,
-- selain jalur lama "<uid>/..." di bucket avatars.
create or replace function public.profile_avatar_guard()
returns trigger language plpgsql set search_path to '' as $$
begin
  if new.avatar_path is not null and new.avatar_path is distinct from old.avatar_path
     and pg_catalog.split_part(new.avatar_path, '/', 1) <> new.id::text
     and new.avatar_path !~ ('^https://stiker\.ninokuu\.site/a/' || new.id::text || '/[0-9a-f-]{36}\.gif$') then
    raise exception 'Foto profil harus berada di folder milik sendiri' using errcode = '42501';
  end if;
  return new;
end;
$$;

-- Aturan bentuk avatar_path ikut menerima alamat GIF R2 milik sendiri (jalur lama "<uid>/berkas" tetap sah).
alter table public.profiles drop constraint if exists profiles_avatar_path;
alter table public.profiles add constraint profiles_avatar_path check (
  avatar_path is null or (
    char_length(avatar_path) <= 200 and (
      avatar_path ~ '^[0-9a-f-]{36}/[A-Za-z0-9._-]+$'
      or avatar_path ~ '^https://stiker\.ninokuu\.site/a/[0-9a-f-]{36}/[0-9a-f-]{36}\.gif$'
    )
  )
);
