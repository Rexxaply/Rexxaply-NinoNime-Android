-- Policy unggah foto profil dan banner di bucket `avatars`: hanya ke folder milik sendiri (<user-id>/...).
-- CATATAN keadaan server, disalin dari database live 2026-12-28. Sudah terpasang, jadi tidak perlu dijalankan; menjalankannya lagi tidak mengubah apa pun.
-- Butuh skema Ninokuu: bucket `avatars` dan public.nk_storage_quota_ok(text) (maks 20 unggahan per hari, 10 berkas per akun).
-- Policy "avatars ..." dan "chat-images ..." milik skema Ninokuu (repo NinoKuu-Manga), sengaja tidak disalin ke sini.
begin;
drop policy if exists nn_avatar_insert on storage.objects;
create policy nn_avatar_insert on storage.objects for insert to authenticated
  with check (bucket_id = 'avatars' and (storage.foldername(name))[1] = (select auth.uid())::text and public.nk_storage_quota_ok('avatars'));
drop policy if exists nn_avatar_update on storage.objects;
create policy nn_avatar_update on storage.objects for update to authenticated
  using (bucket_id = 'avatars' and (storage.foldername(name))[1] = auth.uid()::text)
  with check (bucket_id = 'avatars' and (storage.foldername(name))[1] = auth.uid()::text);
drop policy if exists nn_avatar_delete on storage.objects;
create policy nn_avatar_delete on storage.objects for delete to authenticated
  using (bucket_id = 'avatars' and (storage.foldername(name))[1] = auth.uid()::text);
commit;
