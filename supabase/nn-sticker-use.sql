-- NinoNime: stiker diurutkan berdasarkan seberapa sering dipakai.
-- Jalankan SETELAH nn-chat2.sql dan nn-media.sql. Aman dijalankan ulang.
--   Tab "Semua"   : stiker yang kamu pakai / favoritkan (buatanmu & milik orang lain), paling sering kamu pakai di depan.
--   Tab "Populer" : semua stiker yang dibagikan, paling banyak dipakai semua pengguna di depan.
--   Tab "Buatanku": tetap (nn_sticker_by_user).
-- Pemakaian dihitung otomatis di server setiap ada pesan chat berstiker (tidak bisa dipalsukan dari aplikasi).

create table if not exists public.nn_sticker_use (
  user_id uuid not null references auth.users (id) on delete cascade,
  key text not null references public.nn_stickers (key) on delete cascade,
  n int not null default 0,
  last_at timestamptz not null default now(),
  primary key (user_id, key)
);
create index if not exists nn_sticker_use_key_idx on public.nn_sticker_use (key);
alter table public.nn_sticker_use enable row level security;
revoke all on table public.nn_sticker_use from anon, authenticated;

-- hitung pemakaian dari riwayat chat yang masih ada (hanya sekali berguna; ulang aman karena hasilnya ditimpa)
insert into public.nn_sticker_use (user_id, key, n, last_at)
select c.user_id, c.sticker_key, count(*), max(c.created_at)
from public.nn_chat c join public.nn_stickers s on s.key = c.sticker_key
where c.sticker_key is not null
group by c.user_id, c.sticker_key
on conflict (user_id, key) do update set n = excluded.n, last_at = excluded.last_at;

-- setiap pesan berstiker menambah hitungan pengirimnya
create or replace function public.nn_sticker_use_count()
returns trigger language plpgsql security definer set search_path = public as $$
begin
  if new.sticker_key is not null and exists (select 1 from public.nn_stickers where key = new.sticker_key) then
    insert into public.nn_sticker_use (user_id, key, n, last_at) values (new.user_id, new.sticker_key, 1, now())
    on conflict (user_id, key) do update set n = public.nn_sticker_use.n + 1, last_at = now();
  end if;
  return new;
end $$;
revoke all on function public.nn_sticker_use_count() from public, anon, authenticated;
drop trigger if exists nn_sticker_use_trg on public.nn_chat;
create trigger nn_sticker_use_trg after insert on public.nn_chat for each row execute function public.nn_sticker_use_count();

-- tab "Semua": yang pernah kupakai atau kufavoritkan; pemakaianku terbanyak dulu, seri → terakhir dipakai, lalu terbaru (maks 200)
create or replace function public.nn_sticker_mine_used()
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(public.nn_sticker_json(x.st) order by x.n desc, x.at desc nulls last, (x.st).id desc), '[]'::json) from (
    select st, coalesce(u.n, 0) as n, u.last_at as at
    from public.nn_stickers st
    left join public.nn_sticker_use u on u.key = st.key and u.user_id = auth.uid()
    where u.user_id is not null
       or exists (select 1 from public.nn_sticker_fav f where f.user_id = auth.uid() and f.key = st.key)
    order by coalesce(u.n, 0) desc, u.last_at desc nulls last, st.id desc limit 200) x;
$$;

-- tab "Populer": semua stiker, total pemakaian semua pengguna terbanyak dulu; seri → terbaru. Halaman 60 lewat p_offset.
create or replace function public.nn_sticker_popular(p_offset int default 0)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(public.nn_sticker_json(x.st) order by x.total desc, (x.st).id desc), '[]'::json) from (
    select st, coalesce((select sum(u.n) from public.nn_sticker_use u where u.key = st.key), 0) as total
    from public.nn_stickers st
    order by total desc, st.id desc
    limit 60 offset greatest(p_offset, 0)) x;
$$;

do $$
declare f text;
begin
  foreach f in array array['nn_sticker_mine_used()', 'nn_sticker_popular(int)']
  loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
