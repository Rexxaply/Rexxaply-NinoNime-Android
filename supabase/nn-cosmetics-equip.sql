-- Pasang / lepas kosmetik v2 (avatar_frame, nameplate, profile_effect) milik sendiri. Idempotent; dijalankan manual di Supabase SQL Editor.
-- Setelah nn-cosmetics-v2.sql. Klien tidak punya hak insert langsung yang nyaman untuk upsert, jadi satu RPC kecil yang:
--   - hanya menyentuh baris auth.uid() sendiri,
--   - hanya menerima item yang DIMILIKI dan bertipe sesuai slot (p_item null = lepas),
--   - membuat baris slot bila belum ada (upsert), tanpa mengubah slot lain.
create or replace function public.nn_cosmetic_equip(p_slot text, p_item uuid default null)
returns json language plpgsql security definer set search_path = public as $$
declare
  uid uuid := auth.uid();
begin
  if uid is null then return json_build_object('ok', false, 'error', 'Masuk dulu.'); end if;
  if p_slot not in ('avatar_frame', 'nameplate', 'profile_effect') then
    return json_build_object('ok', false, 'error', 'Slot tidak dikenal.');
  end if;
  if p_item is not null and not exists (
       select 1 from public.user_cosmetics uc join public.cosmetic_items ci on ci.id = uc.item_id
       where uc.user_id = uid and uc.item_id = p_item and ci.type = p_slot) then
    return json_build_object('ok', false, 'error', 'Item ini belum kamu miliki.');
  end if;
  insert into public.user_equipped_cosmetics (user_id) values (uid) on conflict (user_id) do nothing;
  if p_slot = 'avatar_frame' then update public.user_equipped_cosmetics set avatar_frame_id = p_item, updated_at = now() where user_id = uid;
  elsif p_slot = 'nameplate' then update public.user_equipped_cosmetics set nameplate_id = p_item, updated_at = now() where user_id = uid;
  else update public.user_equipped_cosmetics set profile_effect_id = p_item, updated_at = now() where user_id = uid;
  end if;
  return json_build_object('ok', true);
end;
$$;
revoke all on function public.nn_cosmetic_equip(text, uuid) from public, anon;
grant execute on function public.nn_cosmetic_equip(text, uuid) to authenticated;
