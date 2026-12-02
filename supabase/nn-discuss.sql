-- NinoNime: halaman Diskusi (Beranda → 1 diskusi terbaru, "Lihat semua", halaman utas).
-- Jalankan SETELAH nn-media.sql. Aman dijalankan ulang. Tidak mengubah tabel, hanya menambah 2 fungsi baca.

-- Daftar diskusi = komentar utama (bukan balasan) dari semua anime & episode, terbaru dulu.
create or replace function public.nn_discuss_list(p_before bigint default null, p_limit int default 20)
returns json language sql stable security definer set search_path = public as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from (
    select c.id, c.body, c.created_at, c.anime_id, c.episode, c.image_key, c.image_w, c.image_h,
           coalesce(c.anime_title, '') as title, coalesce(c.anime_cover, '') as cover,
           public.nn_uname(c.user_id) as name, public.nn_uavatar(c.user_id) as avatar,
           public.nn_uverified(c.user_id) as verified, (c.user_id = auth.uid()) as mine,
           (select count(*) from public.nn_comments r where r.root_id = c.id and not r.hidden) as replies
    from public.nn_comments c
    where c.root_id is null and not c.hidden and (p_before is null or c.id < p_before)
    order by c.id desc limit least(greatest(p_limit, 1), 50)) x;
$$;

-- Satu diskusi (komentar utama) untuk halaman utas; null bila tidak ada / sudah dihapus.
create or replace function public.nn_discuss_get(p_id bigint)
returns json language sql stable security definer set search_path = public as $$
  select row_to_json(x) from (
    select c.id, c.body, c.created_at, c.anime_id, c.episode, c.image_key, c.image_w, c.image_h,
           coalesce(c.anime_title, '') as title, coalesce(c.anime_cover, '') as cover,
           public.nn_uname(c.user_id) as name, public.nn_uavatar(c.user_id) as avatar,
           public.nn_uverified(c.user_id) as verified, (c.user_id = auth.uid()) as mine,
           (select count(*) from public.nn_comments r where r.root_id = c.id and not r.hidden) as replies
    from public.nn_comments c
    where c.id = p_id and c.root_id is null and not c.hidden) x;
$$;

do $$
declare f text;
begin
  foreach f in array array['nn_discuss_list(bigint,int)', 'nn_discuss_get(bigint)']
  loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;
