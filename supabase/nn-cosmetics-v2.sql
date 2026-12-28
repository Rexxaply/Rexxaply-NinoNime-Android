-- Kosmetik, Bundle & Promo Event (v2.0): skema, keamanan (RLS), RPC transaksional.
-- Jalankan SEKALI di SQL Editor Supabase (aman diulang). Butuh nn-profil.sql (nn_wallet, nn_coin_log), nn-dev.sql (nn_is_admin / nn_admins)
-- dan skema Ninokuu (profiles, is_dev). Tidak mengubah toko bingkai lama (nn_frame_*): dua sistem berjalan berdampingan.
--
-- Catatan keputusan (hasil inspeksi skema yang ada):
--  * Saldo koin ada di nn_wallet.coins (bukan profiles); riwayat di nn_coin_log → RPC di sini memakai keduanya.
--  * profiles.role sekarang dibatasi ('user','moderator','developer'). 'moderator' DIPERTAHANKAN (dipakai is_staff() Ninokuu);
--    nilai 'vip' dan 'admin' ditambahkan.
--  * public.is_staff() SUDAH ADA di Ninokuu (moderator/developer; dipakai kebijakan chat_messages, chat_reports, bug_reports,
--    mod_restrict, mod_set_hidden) → TIDAK diubah. Staf kosmetik memakai nn_is_staff() (admin/developer, plus admin lama di nn_admins).
--  * is_developer() baru (role = 'developer', tidak dibanned); is_dev() lama dibiarkan.

-- ---------- 0. Role & fungsi bantu ----------
alter table public.profiles drop constraint if exists profiles_role_valid;
alter table public.profiles add constraint profiles_role_valid
  check (role = any (array['user'::text, 'vip'::text, 'moderator'::text, 'admin'::text, 'developer'::text]));

-- developer saja
create or replace function public.is_developer()
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'developer' and not p.banned);
$$;

-- staf kosmetik: role admin / developer, atau admin NinoNime lama (tabel nn_admins) supaya admin yang sudah ada tidak terkunci
create or replace function public.nn_is_staff()
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.profiles p where p.id = auth.uid() and p.role in ('admin', 'developer') and not p.banned)
      or exists (select 1 from public.nn_admins a where a.user_id = auth.uid());
$$;

-- role pemanggil untuk dicatat di audit ('admin' bila hanya terdaftar di nn_admins)
create or replace function public.nn_actor_role()
returns text language sql stable security definer set search_path = '' as $$
  select coalesce(
    (select p.role from public.profiles p where p.id = auth.uid() and p.role in ('admin', 'developer')),
    case when exists (select 1 from public.nn_admins a where a.user_id = auth.uid()) then 'admin' end,
    (select p.role from public.profiles p where p.id = auth.uid()),
    'user');
$$;

create or replace function public.cosmetics_touch_updated_at()
returns trigger language plpgsql set search_path = '' as $$
begin new.updated_at := now(); return new; end;
$$;

-- ---------- 1. Katalog item ----------
create table if not exists public.cosmetic_items (
  id uuid primary key default gen_random_uuid(),
  slug text not null unique check (slug ~ '^[a-z0-9][a-z0-9_-]{1,63}$'),
  name text not null check (char_length(btrim(name)) between 1 and 60),
  description text not null default '' check (char_length(description) <= 400),
  type text not null check (type in ('avatar_frame', 'nameplate', 'profile_effect')),
  rarity text not null default 'common' check (rarity in ('common', 'rare', 'epic', 'legendary', 'special')),
  obtain_method text not null default 'shop' check (obtain_method in ('shop', 'bundle_only', 'event', 'role_exclusive')),
  required_role text check (required_role in ('user', 'vip', 'moderator', 'admin', 'developer')),
  -- aset di Cloudflare R2 (*_anim.webp, *_static.webp, *_intro_anim.webp)
  animated_url text not null check (animated_url ~ '^https://' and char_length(animated_url) <= 500),
  static_url text not null check (static_url ~ '^https://' and char_length(static_url) <= 500),
  intro_url text check (intro_url ~ '^https://' and char_length(intro_url) <= 500),
  scale numeric(4, 2) not null default 1.22 check (scale between 0.50 and 3.00),
  price_coins int check (price_coins is null or price_coins >= 0),
  tag text check (tag is null or char_length(tag) <= 24),
  is_new boolean not null default false,
  is_limited boolean not null default false,
  is_active boolean not null default true,
  sort_order int not null default 0,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint cosmetic_intro_only_effect check (intro_url is null or type = 'profile_effect'),
  constraint cosmetic_shop_needs_price check (obtain_method <> 'shop' or price_coins is not null),
  constraint cosmetic_role_needs_role check (obtain_method <> 'role_exclusive' or required_role is not null)
);
create index if not exists cosmetic_items_shop_idx on public.cosmetic_items (is_active, type, sort_order);
drop trigger if exists cosmetic_items_touch on public.cosmetic_items;
create trigger cosmetic_items_touch before update on public.cosmetic_items for each row execute function public.cosmetics_touch_updated_at();

-- ---------- 2. Bundle ----------
create table if not exists public.cosmetic_bundles (
  id uuid primary key default gen_random_uuid(),
  slug text not null unique check (slug ~ '^[a-z0-9][a-z0-9_-]{1,63}$'),
  name text not null check (char_length(btrim(name)) between 1 and 60),
  description text not null default '' check (char_length(description) <= 400),
  price_coins int not null check (price_coins >= 0),
  original_price_coins int check (original_price_coins is null or original_price_coins >= 0),
  banner_url text check (banner_url ~ '^https://' and char_length(banner_url) <= 500),
  rarity text not null default 'epic' check (rarity in ('common', 'rare', 'epic', 'legendary', 'special')),
  is_limited boolean not null default false,
  available_from timestamptz,
  available_until timestamptz,
  is_active boolean not null default true,
  sort_order int not null default 0,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint cosmetic_bundle_window check (available_until is null or available_from is null or available_until > available_from)
);
create index if not exists cosmetic_bundles_idx on public.cosmetic_bundles (is_active, sort_order);
drop trigger if exists cosmetic_bundles_touch on public.cosmetic_bundles;
create trigger cosmetic_bundles_touch before update on public.cosmetic_bundles for each row execute function public.cosmetics_touch_updated_at();

create table if not exists public.cosmetic_bundle_items (
  bundle_id uuid not null references public.cosmetic_bundles (id) on delete cascade,
  item_id uuid not null references public.cosmetic_items (id) on delete restrict,
  primary key (bundle_id, item_id)
);
create index if not exists cosmetic_bundle_items_item_idx on public.cosmetic_bundle_items (item_id);

-- ---------- 3. Kepemilikan & slot terpasang ----------
create table if not exists public.user_cosmetics (
  user_id uuid not null references auth.users (id) on delete cascade,
  item_id uuid not null references public.cosmetic_items (id) on delete cascade,
  source text not null check (source in ('purchase', 'bundle', 'event', 'compensation', 'role_grant')),
  acquired_at timestamptz not null default now(),
  primary key (user_id, item_id)       -- = unique(user_id, item_id)
);
create index if not exists user_cosmetics_item_idx on public.user_cosmetics (item_id);

create table if not exists public.user_equipped_cosmetics (
  user_id uuid primary key references auth.users (id) on delete cascade,
  avatar_frame_id uuid references public.cosmetic_items (id) on delete set null,
  nameplate_id uuid references public.cosmetic_items (id) on delete set null,
  profile_effect_id uuid references public.cosmetic_items (id) on delete set null,
  updated_at timestamptz not null default now()
);
create index if not exists user_equipped_frame_idx on public.user_equipped_cosmetics (avatar_frame_id) where avatar_frame_id is not null;
create index if not exists user_equipped_plate_idx on public.user_equipped_cosmetics (nameplate_id) where nameplate_id is not null;
create index if not exists user_equipped_effect_idx on public.user_equipped_cosmetics (profile_effect_id) where profile_effect_id is not null;
drop trigger if exists user_equipped_touch on public.user_equipped_cosmetics;
create trigger user_equipped_touch before update on public.user_equipped_cosmetics for each row execute function public.cosmetics_touch_updated_at();

-- ---------- 4. Promo event ----------
create table if not exists public.promo_events (
  id uuid primary key default gen_random_uuid(),
  title text not null check (char_length(btrim(title)) between 1 and 80),
  message text not null default '' check (char_length(message) <= 300),
  event_type text not null check (event_type in ('topup_bonus', 'shop_discount', 'announcement')),
  multiplier numeric(4, 2) not null default 1.00 check (multiplier between 1.00 and 10.00),
  discount_percent int not null default 0 check (discount_percent between 0 and 90),
  banner_url text check (banner_url ~ '^https://' and char_length(banner_url) <= 500),
  starts_at timestamptz not null,
  ends_at timestamptz not null,
  is_active boolean not null default true,
  push_sent_at timestamptz,           -- terisi sekali saat push FCM dikirim (cegah notif ganda)
  created_by uuid references auth.users (id) on delete set null default auth.uid(),
  created_at timestamptz not null default now(),
  constraint promo_window check (ends_at > starts_at),
  constraint promo_topup_needs_mult check (event_type <> 'topup_bonus' or multiplier > 1.00),
  constraint promo_discount_needs_pct check (event_type <> 'shop_discount' or discount_percent > 0)
);
create index if not exists promo_events_active_idx on public.promo_events (is_active, starts_at, ends_at);

-- pengganda top-up aktif (1.00 bila tidak ada promo); terbesar yang menang. Dipakai Edge Function / nn_topup_credit di tahap berikutnya.
create or replace function public.get_active_topup_multiplier()
returns numeric language sql stable security definer set search_path = '' as $$
  select coalesce(max(multiplier), 1.00)::numeric
  from public.promo_events
  where is_active and event_type = 'topup_bonus' and now() >= starts_at and now() < ends_at;
$$;

-- diskon toko aktif (persen; 0 bila tidak ada), dipakai RPC pembelian
create or replace function public.get_active_shop_discount()
returns int language sql stable security definer set search_path = '' as $$
  select coalesce(max(discount_percent), 0)::int
  from public.promo_events
  where is_active and event_type = 'shop_discount' and now() >= starts_at and now() < ends_at;
$$;

-- realtime: klien mendengar promo baru / dimatikan (RLS tetap berlaku; jendela waktu dihitung di klien dari starts_at/ends_at)
do $$
begin
  if not exists (select 1 from pg_publication_tables where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'promo_events') then
    alter publication supabase_realtime add table public.promo_events;
  end if;
end $$;

-- ---------- 5. Log audit ----------
create table if not exists public.admin_audit_logs (
  id bigint generated always as identity primary key,
  actor_id uuid references auth.users (id) on delete set null,
  actor_role text not null,
  action text not null check (char_length(action) <= 80),
  target_table text check (target_table is null or char_length(target_table) <= 64),
  target_id text check (target_id is null or char_length(target_id) <= 128),
  reason text check (reason is null or char_length(reason) <= 300),
  payload jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
create index if not exists admin_audit_logs_idx on public.admin_audit_logs (created_at desc);
create index if not exists admin_audit_logs_actor_idx on public.admin_audit_logs (actor_id, created_at desc);

-- semua perubahan katalog / bundle / promo oleh staf tercatat otomatis (tanpa bisa dilewati dari klien)
create or replace function public.cosmetics_audit_row()
returns trigger language plpgsql security definer set search_path = '' as $$
declare j jsonb; k text;
begin
  j := to_jsonb(case when tg_op = 'DELETE' then old else new end);
  k := case tg_table_name when 'cosmetic_bundle_items' then (j ->> 'bundle_id') || ':' || (j ->> 'item_id') else j ->> 'id' end;
  insert into public.admin_audit_logs (actor_id, actor_role, action, target_table, target_id, payload)
  values (auth.uid(), public.nn_actor_role(), tg_table_name || '.' || lower(tg_op), tg_table_name, k,
    case when tg_op = 'UPDATE' then jsonb_build_object('old', to_jsonb(old) - 'push_sent_at', 'new', to_jsonb(new)) else j end);
  return case when tg_op = 'DELETE' then old else new end;
end;
$$;
-- hanya saat ada pengguna login (migrasi / service role tanpa auth.uid() tidak dicatat sebagai staf palsu)
do $$
declare t text;
begin
  foreach t in array array['cosmetic_items', 'cosmetic_bundles', 'cosmetic_bundle_items', 'promo_events'] loop
    execute format('drop trigger if exists %I on public.%I', t || '_audit', t);
    execute format('create trigger %I after insert or update or delete on public.%I for each row when (auth.uid() is not null) execute function public.cosmetics_audit_row()', t || '_audit', t);
  end loop;
end $$;

-- ---------- 6. RLS ----------
alter table public.cosmetic_items enable row level security;
alter table public.cosmetic_bundles enable row level security;
alter table public.cosmetic_bundle_items enable row level security;
alter table public.user_cosmetics enable row level security;
alter table public.user_equipped_cosmetics enable row level security;
alter table public.promo_events enable row level security;
alter table public.admin_audit_logs enable row level security;

revoke all on table public.cosmetic_items, public.cosmetic_bundles, public.cosmetic_bundle_items, public.user_cosmetics,
  public.user_equipped_cosmetics, public.promo_events, public.admin_audit_logs from anon, authenticated;
grant select on public.cosmetic_items, public.cosmetic_bundles, public.cosmetic_bundle_items, public.promo_events to anon, authenticated;
grant insert, update, delete on public.cosmetic_items, public.cosmetic_bundles, public.cosmetic_bundle_items, public.promo_events to authenticated;
grant select on public.user_cosmetics to authenticated;                             -- tanpa insert/update/delete: hanya lewat RPC
grant select on public.user_cosmetics to anon;                                      -- hak tabel saja (kebijakan katalog memeriksanya); tanpa policy untuk anon → 0 baris
grant select on public.user_equipped_cosmetics to anon, authenticated;
grant insert, update on public.user_equipped_cosmetics to authenticated;
grant insert on public.admin_audit_logs to authenticated;                           -- + select di bawah, hanya developer
grant select on public.admin_audit_logs to authenticated;

-- katalog: aktif dibaca publik; item nonaktif tetap terlihat bagi staf, pemiliknya, dan saat sedang dipakai orang (supaya profil tetap bisa dirender)
drop policy if exists cosmetic_items_read on public.cosmetic_items;
create policy cosmetic_items_read on public.cosmetic_items for select using (
  is_active or public.nn_is_staff()
  or exists (select 1 from public.user_cosmetics uc where uc.item_id = cosmetic_items.id and uc.user_id = (select auth.uid()))
  or exists (select 1 from public.user_equipped_cosmetics e where cosmetic_items.id in (e.avatar_frame_id, e.nameplate_id, e.profile_effect_id)));
drop policy if exists cosmetic_items_staff_write on public.cosmetic_items;
create policy cosmetic_items_staff_write on public.cosmetic_items for all to authenticated using (public.nn_is_staff()) with check (public.nn_is_staff());

drop policy if exists cosmetic_bundles_read on public.cosmetic_bundles;
create policy cosmetic_bundles_read on public.cosmetic_bundles for select using (is_active or public.nn_is_staff());
drop policy if exists cosmetic_bundles_staff_write on public.cosmetic_bundles;
create policy cosmetic_bundles_staff_write on public.cosmetic_bundles for all to authenticated using (public.nn_is_staff()) with check (public.nn_is_staff());

drop policy if exists cosmetic_bundle_items_read on public.cosmetic_bundle_items;
create policy cosmetic_bundle_items_read on public.cosmetic_bundle_items for select using (
  public.nn_is_staff() or exists (select 1 from public.cosmetic_bundles b where b.id = bundle_id and b.is_active));
drop policy if exists cosmetic_bundle_items_staff_write on public.cosmetic_bundle_items;
create policy cosmetic_bundle_items_staff_write on public.cosmetic_bundle_items for all to authenticated using (public.nn_is_staff()) with check (public.nn_is_staff());

-- promo: yang aktif & sedang berlaku dibaca publik; staf melihat semua
drop policy if exists promo_events_read on public.promo_events;
create policy promo_events_read on public.promo_events for select using (
  (is_active and now() >= starts_at and now() < ends_at) or public.nn_is_staff());
drop policy if exists promo_events_staff_write on public.promo_events;
create policy promo_events_staff_write on public.promo_events for all to authenticated using (public.nn_is_staff()) with check (public.nn_is_staff());

-- kepemilikan: hanya milik sendiri, tanpa insert dari klien
drop policy if exists user_cosmetics_own_read on public.user_cosmetics;
create policy user_cosmetics_own_read on public.user_cosmetics for select to authenticated using (user_id = (select auth.uid()));

-- slot terpasang: baca publik; tulis hanya untuk diri sendiri dan hanya item yang dimiliki + bertipe sesuai slot
create or replace function public.cosmetic_owned_as(p_item uuid, p_type text)
returns boolean language sql stable security definer set search_path = '' as $$
  select p_item is null or exists (
    select 1 from public.user_cosmetics uc join public.cosmetic_items ci on ci.id = uc.item_id
    where uc.user_id = auth.uid() and uc.item_id = p_item and ci.type = p_type);
$$;
drop policy if exists user_equipped_read on public.user_equipped_cosmetics;
create policy user_equipped_read on public.user_equipped_cosmetics for select using (true);
drop policy if exists user_equipped_insert on public.user_equipped_cosmetics;
create policy user_equipped_insert on public.user_equipped_cosmetics for insert to authenticated with check (
  user_id = (select auth.uid())
  and public.cosmetic_owned_as(avatar_frame_id, 'avatar_frame')
  and public.cosmetic_owned_as(nameplate_id, 'nameplate')
  and public.cosmetic_owned_as(profile_effect_id, 'profile_effect'));
drop policy if exists user_equipped_update on public.user_equipped_cosmetics;
create policy user_equipped_update on public.user_equipped_cosmetics for update to authenticated
  using (user_id = (select auth.uid()))
  with check (
    user_id = (select auth.uid())
    and public.cosmetic_owned_as(avatar_frame_id, 'avatar_frame')
    and public.cosmetic_owned_as(nameplate_id, 'nameplate')
    and public.cosmetic_owned_as(profile_effect_id, 'profile_effect'));

-- audit: staf boleh menulis (atas nama dirinya), HANYA developer yang boleh membaca; tanpa update/delete
drop policy if exists admin_audit_insert on public.admin_audit_logs;
create policy admin_audit_insert on public.admin_audit_logs for insert to authenticated with check (
  public.nn_is_staff() and actor_id = (select auth.uid()) and actor_role = public.nn_actor_role());
drop policy if exists admin_audit_read on public.admin_audit_logs;
create policy admin_audit_read on public.admin_audit_logs for select to authenticated using (public.is_developer());

-- ---------- 7. RPC transaksional ----------
-- beli 1 item toko dengan koin (diskon toko aktif ikut dihitung)
create or replace function public.purchase_cosmetic(p_item_id uuid)
returns json language plpgsql security definer set search_path = '' as $$
declare
  uid uuid := auth.uid(); it public.cosmetic_items; my_role text; disc int; price int; coins int;
begin
  if uid is null then raise exception 'login' using errcode = '42501'; end if;
  select * into it from public.cosmetic_items where id = p_item_id;
  if not found or not it.is_active then return json_build_object('ok', false, 'error', 'Item tidak ditemukan.'); end if;
  if it.obtain_method <> 'shop' then return json_build_object('ok', false, 'error', 'Item ini tidak dijual satuan.'); end if;
  if it.required_role is not null then
    select role into my_role from public.profiles where id = uid;
    if coalesce(my_role, 'user') <> it.required_role and not public.nn_is_staff() then
      return json_build_object('ok', false, 'error', 'Item ini khusus role ' || it.required_role || '.');
    end if;
  end if;
  if exists (select 1 from public.user_cosmetics where user_id = uid and item_id = it.id) then
    return json_build_object('ok', false, 'error', 'Kamu sudah punya item ini.');
  end if;
  disc := public.get_active_shop_discount();
  price := ceil(it.price_coins * (100 - disc) / 100.0)::int;
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  select w.coins into coins from public.nn_wallet w where w.user_id = uid for update;     -- kunci dompet: pembelian ganda berurutan
  if coins < price then return json_build_object('ok', false, 'error', 'Koinmu belum cukup.', 'coins', coins); end if;
  update public.nn_wallet set coins = nn_wallet.coins - price where user_id = uid returning nn_wallet.coins into coins;
  insert into public.user_cosmetics (user_id, item_id, source) values (uid, it.id, 'purchase');
  insert into public.nn_coin_log (user_id, kind, amount) values (uid, 'cosmetic:' || it.slug, -price);
  return json_build_object('ok', true, 'coins', coins, 'charged', price, 'discount_percent', disc);
end;
$$;

-- beli bundle: potong koin sekali, seluruh item masuk (yang sudah dimiliki dilewati).
-- Sama dengan yang terpasang di server (disalin 2026-12-28). Urutannya penting: versi lama mengecek kepemilikan sebelum mengunci dompet,
-- jadi dua permintaan bersamaan bisa memotong koin dua kali.
create or replace function public.purchase_bundle(p_bundle_id uuid)
returns json language plpgsql security definer set search_path = '' as $$
declare
  uid uuid := auth.uid(); b public.cosmetic_bundles; disc int; price int; coins int; added int; total int;
begin
  if uid is null then raise exception 'login' using errcode = '42501'; end if;
  -- dompet dikunci PALING AWAL: pembelian ganda berurutan, cek kepemilikan di bawah selalu melihat hasil pembelian sebelumnya
  insert into public.nn_wallet (user_id) values (uid) on conflict do nothing;
  select w.coins into coins from public.nn_wallet w where w.user_id = uid for update;
  select * into b from public.cosmetic_bundles where id = p_bundle_id;
  if not found or not b.is_active then return json_build_object('ok', false, 'error', 'Bundle tidak ditemukan.'); end if;
  if (b.available_from is not null and now() < b.available_from) or (b.available_until is not null and now() >= b.available_until) then
    return json_build_object('ok', false, 'error', 'Bundle ini sedang tidak dijual.');
  end if;
  select count(*) into total from public.cosmetic_bundle_items where bundle_id = b.id;
  if total = 0 then return json_build_object('ok', false, 'error', 'Bundle ini belum berisi item.'); end if;
  if not exists (
    select 1 from public.cosmetic_bundle_items bi
    where bi.bundle_id = b.id and not exists (select 1 from public.user_cosmetics uc where uc.user_id = uid and uc.item_id = bi.item_id)
  ) then return json_build_object('ok', false, 'error', 'Kamu sudah punya semua item di bundle ini.'); end if;
  disc := public.get_active_shop_discount();
  price := ceil(b.price_coins * (100 - disc) / 100.0)::int;
  if coins < price then return json_build_object('ok', false, 'error', 'Koinmu belum cukup.', 'coins', coins); end if;
  -- item dulu, koin belakangan: tidak ada item baru = tidak ada potongan (mis. staf memberi item yang sama pada saat bersamaan)
  with ins as (
    insert into public.user_cosmetics (user_id, item_id, source)
    select uid, bi.item_id, 'bundle' from public.cosmetic_bundle_items bi where bi.bundle_id = b.id
    on conflict (user_id, item_id) do nothing returning 1)
  select count(*) into added from ins;
  if added = 0 then return json_build_object('ok', false, 'error', 'Kamu sudah punya semua item di bundle ini.'); end if;
  update public.nn_wallet set coins = nn_wallet.coins - price where user_id = uid returning nn_wallet.coins into coins;
  insert into public.nn_coin_log (user_id, kind, amount) values (uid, 'bundle:' || b.slug, -price);
  return json_build_object('ok', true, 'coins', coins, 'charged', price, 'discount_percent', disc, 'items_added', added, 'items_total', total);
end;
$$;

-- khusus staf: beri item ke pengguna (kompensasi / event / role); alasan wajib; tercatat di audit
create or replace function public.staff_grant_cosmetic(p_target_user_id uuid, p_item_id uuid, p_reason text, p_source text default 'compensation')
returns json language plpgsql security definer set search_path = '' as $$
declare it public.cosmetic_items; r text := btrim(coalesce(p_reason, '')); inserted int;
begin
  if not public.nn_is_staff() then raise exception 'Khusus staf.' using errcode = '42501'; end if;
  if char_length(r) < 3 or char_length(r) > 300 then return json_build_object('ok', false, 'error', 'Alasan wajib diisi (3–300 karakter).'); end if;
  if p_source not in ('event', 'compensation', 'role_grant') then return json_build_object('ok', false, 'error', 'Sumber tidak valid.'); end if;
  select * into it from public.cosmetic_items where id = p_item_id;
  if not found then return json_build_object('ok', false, 'error', 'Item tidak ditemukan.'); end if;
  if not exists (select 1 from auth.users where id = p_target_user_id) then return json_build_object('ok', false, 'error', 'Pengguna tidak ditemukan.'); end if;
  insert into public.user_cosmetics (user_id, item_id, source) values (p_target_user_id, it.id, p_source) on conflict (user_id, item_id) do nothing;
  get diagnostics inserted = row_count;
  insert into public.admin_audit_logs (actor_id, actor_role, action, target_table, target_id, reason, payload)
  values (auth.uid(), public.nn_actor_role(), 'staff_grant_cosmetic', 'user_cosmetics', p_target_user_id::text || ':' || it.id::text, r,
    jsonb_build_object('item_slug', it.slug, 'source', p_source, 'already_owned', inserted = 0));
  return json_build_object('ok', true, 'granted', inserted = 1, 'already_owned', inserted = 0);
end;
$$;

-- ---------- 8. Hak panggil ----------
revoke all on function
  public.is_developer(), public.nn_is_staff(), public.nn_actor_role(), public.cosmetic_owned_as(uuid, text),
  public.get_active_topup_multiplier(), public.get_active_shop_discount(),
  public.purchase_cosmetic(uuid), public.purchase_bundle(uuid), public.staff_grant_cosmetic(uuid, uuid, text, text),
  public.cosmetics_audit_row()
from public, anon, authenticated;
-- dipakai di kebijakan RLS (anon ikut membaca katalog) → harus bisa dieksekusi pemanggil; hasilnya false untuk anon
grant execute on function public.is_developer(), public.nn_is_staff(), public.nn_actor_role(), public.cosmetic_owned_as(uuid, text) to anon, authenticated;
grant execute on function public.get_active_topup_multiplier(), public.get_active_shop_discount() to anon, authenticated, service_role;
grant execute on function public.purchase_cosmetic(uuid), public.purchase_bundle(uuid), public.staff_grant_cosmetic(uuid, uuid, text, text) to authenticated;
