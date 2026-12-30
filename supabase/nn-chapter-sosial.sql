-- Reaksi 5 emote + komentar per chapter komik (kartu pembatas chapter di pembaca, mode Scroll).
-- Jalankan SEKALI di Supabase > SQL Editor. Aman dijalankan ulang; tidak menyentuh isi tabel lama.
--
-- Kenapa tabel baru, bukan nn_comments: nn_comments memakai anime_id berupa angka, sedangkan id komik berupa teks. Daftar Diskusi, Recap,
-- dan aktivitas profil juga membaca nn_comments langsung, jadi komentar komik di sana akan muncul sebagai anime yang tidak ada.
-- Kolom, aturan (300 huruf, jeda 5 detik, 20 per jam, keypass, pembatasan akun), dan koinnya disamakan dengan nn_comments.
--
-- Keamanan: ketiga tabel ber-RLS tanpa kebijakan dan tanpa izin untuk anon/authenticated, jadi tidak bisa dibaca atau ditulis langsung.
-- Semua lewat fungsi di bawah, yang memakai auth.uid() (pengguna tidak bisa mengaku sebagai orang lain).

begin;

-- ---------------------------------------------------------------------------------------------------------------- tabel
create table if not exists public.nn_chapter_reactions (
  source        text not null,
  comic_id      text not null,
  chapter_id    text not null,                                   -- nomor chapter, sama dengan kolom likes.chapter (tetap saat situs ganti alamat)
  user_id       uuid not null default auth.uid() references auth.users (id) on delete cascade,
  reaction_type text not null,
  created_at    timestamptz not null default now(),
  updated_at    timestamptz not null default now(),
  constraint nn_chapter_reactions_pkey primary key (source, comic_id, chapter_id, user_id),   -- 1 akun = 1 reaksi per chapter
  constraint nn_chapter_reactions_type check (reaction_type in ('like', 'love', 'laugh', 'sad', 'angry')),
  constraint nn_chapter_reactions_len check (char_length(source) <= 40 and char_length(comic_id) <= 300 and char_length(chapter_id) between 1 and 40)
);
create index if not exists nn_chapter_reactions_user on public.nn_chapter_reactions (user_id);

create table if not exists public.nn_chapter_comments (
  id          bigint generated always as identity primary key,
  user_id     uuid not null default auth.uid() references auth.users (id) on delete cascade,
  source      text not null,
  comic_id    text not null,
  chapter_id  text not null,
  body        text not null,
  spoiler     boolean not null default false,
  comic_title text,
  comic_cover text,
  reply_to    bigint references public.nn_chapter_comments (id) on delete set null,
  root_id     bigint references public.nn_chapter_comments (id) on delete cascade,
  image_key   text,
  image_w     integer,
  image_h     integer,
  hidden      boolean not null default false,
  created_at  timestamptz not null default now(),
  constraint nn_chapter_comments_len check (char_length(body) <= 300 and (btrim(body) <> '' or image_key is not null)),
  constraint nn_chapter_comments_ref check (char_length(source) <= 40 and char_length(comic_id) <= 300 and char_length(chapter_id) between 1 and 40)
);
create index if not exists nn_chapter_comments_room on public.nn_chapter_comments (source, comic_id, chapter_id, id desc);
create index if not exists nn_chapter_comments_root on public.nn_chapter_comments (root_id, id) where root_id is not null;
create index if not exists nn_chapter_comments_reply on public.nn_chapter_comments (reply_to) where reply_to is not null;
create index if not exists nn_chapter_comments_user on public.nn_chapter_comments (user_id, created_at desc);

create table if not exists public.nn_chapter_comment_likes (
  comment_id bigint not null references public.nn_chapter_comments (id) on delete cascade,
  user_id    uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  constraint nn_chapter_comment_likes_pkey primary key (comment_id, user_id)
);
create index if not exists nn_chapter_comment_likes_user on public.nn_chapter_comment_likes (user_id);

alter table public.nn_chapter_reactions     enable row level security;
alter table public.nn_chapter_comments      enable row level security;
alter table public.nn_chapter_comment_likes enable row level security;
revoke all on public.nn_chapter_reactions, public.nn_chapter_comments, public.nn_chapter_comment_likes from public, anon, authenticated;

-- akun yang dibisukan/diblokir admin tidak bisa berkomentar, dan koin komentar memakai jatah harian yang sama dengan komentar anime
drop trigger if exists nn_chapter_comments_restrict on public.nn_chapter_comments;
create trigger nn_chapter_comments_restrict before insert on public.nn_chapter_comments for each row execute function public.nn_restrict_guard();
drop trigger if exists nn_chapter_comments_coin on public.nn_chapter_comments;
create trigger nn_chapter_comments_coin after insert on public.nn_chapter_comments for each row execute function public.nn_coin_on_comment();

-- ---------------------------------------------------------------------------------------------------------------- pembantu (internal)
-- Sah bila sumbernya sumber komik biasa: berkas di HP ('local') dan komik 18+ ('doujindesu') tidak punya reaksi maupun komentar.
create or replace function public.nn_chapter_ref_ok(p_source text, p_comic text, p_chapter text)
returns boolean language sql immutable set search_path to '' as $$
  select coalesce(p_source in ('komiku', 'kiryuu', 'shinigami', 'westmanga', 'bacakomik')
    and pg_catalog.btrim(p_comic) <> '' and pg_catalog.char_length(p_comic) <= 300 and p_comic !~ '[[:cntrl:]]'
    and pg_catalog.btrim(p_chapter) <> '' and pg_catalog.char_length(p_chapter) <= 40 and p_chapter !~ '[[:cntrl:]]', false);
$$;

create or replace function public.nn_chapter_social_json(p_source text, p_comic text, p_chapter text)
returns json language sql stable security definer set search_path to 'public' as $$
  select json_build_object(
    'reactions', coalesce((select json_object_agg(t.reaction_type, t.n) from (
        select r.reaction_type, count(*) as n from public.nn_chapter_reactions r
        where r.source = p_source and r.comic_id = p_comic and r.chapter_id = p_chapter group by r.reaction_type) t), '{}'::json),
    'mine', (select r.reaction_type from public.nn_chapter_reactions r
        where r.source = p_source and r.comic_id = p_comic and r.chapter_id = p_chapter and r.user_id = auth.uid()),
    'comments', (select count(*) from public.nn_chapter_comments c
        where c.source = p_source and c.comic_id = p_comic and c.chapter_id = p_chapter and not c.hidden));
$$;

-- ---------------------------------------------------------------------------------------------------------------- reaksi
-- Jumlah tiap reaksi, reaksiku, dan jumlah komentar satu chapter.
create or replace function public.nn_chapter_social(p_source text, p_comic text, p_chapter text)
returns json language plpgsql stable security definer set search_path to 'public' as $$
begin
  if not public.nn_has_keypass() or not public.nn_chapter_ref_ok(p_source, p_comic, p_chapter) then
    return json_build_object('reactions', '{}'::json, 'mine', null, 'comments', 0);
  end if;
  return public.nn_chapter_social_json(p_source, p_comic, p_chapter);
end;
$$;

-- p_type = reaksi yang diinginkan; null = dibatalkan. Menyebut KEADAAN AKHIR (bukan "balik"), jadi permintaan yang terkirim dua kali tetap benar.
create or replace function public.nn_chapter_react(p_source text, p_comic text, p_chapter text, p_type text default null)
returns json language plpgsql security definer set search_path to 'public' as $$
declare uid uuid := auth.uid();
begin
  if uid is null then raise exception 'Masuk dulu untuk memberi reaksi.'; end if;
  if not public.nn_has_keypass() then raise exception 'Butuh keypass untuk memberi reaksi.'; end if;
  if not public.nn_chapter_ref_ok(p_source, p_comic, p_chapter) then raise exception 'Chapter tidak sah.'; end if;
  if p_type is not null and p_type not in ('like', 'love', 'laugh', 'sad', 'angry') then raise exception 'Reaksi tidak dikenal.'; end if;
  perform pg_advisory_xact_lock(hashtextextended('nnchreact:' || uid::text, 0));
  if p_type is null then
    delete from public.nn_chapter_reactions where source = p_source and comic_id = p_comic and chapter_id = p_chapter and user_id = uid;
  else
    if not exists (select 1 from public.nn_chapter_reactions where source = p_source and comic_id = p_comic and chapter_id = p_chapter and user_id = uid)
       and (select count(*) from public.nn_chapter_reactions where user_id = uid) >= 5000 then
      raise exception 'Batas 5000 reaksi tercapai. Batalkan beberapa reaksi dulu.';
    end if;
    insert into public.nn_chapter_reactions (source, comic_id, chapter_id, user_id, reaction_type)
    values (p_source, p_comic, p_chapter, uid, p_type)
    on conflict on constraint nn_chapter_reactions_pkey do update set reaction_type = excluded.reaction_type, updated_at = now()
      where nn_chapter_reactions.reaction_type is distinct from excluded.reaction_type;
  end if;
  return public.nn_chapter_social_json(p_source, p_comic, p_chapter);
end;
$$;

-- ---------------------------------------------------------------------------------------------------------------- komentar
-- Satu bentuk baris untuk komentar utama dan balasan (nama kolomnya sama dengan nn_comment_list).
create or replace function public.nn_chapter_comment_rows(p_ids bigint[])
returns table (id bigint, body text, spoiler boolean, created_at timestamptz, image_key text, image_w int, image_h int, name text, avatar text,
               verified boolean, mine boolean, can_delete boolean, exp bigint, role text, reply_to bigint, root_id bigint, reply_name text,
               replies bigint, likes bigint, liked boolean)
language sql stable security definer set search_path to 'public' as $$
  select c.id, c.body, c.spoiler, c.created_at, c.image_key, c.image_w, c.image_h, public.nn_uname(c.user_id), public.nn_uavatar(c.user_id),
         public.nn_uverified(c.user_id), c.user_id = auth.uid(), c.user_id = auth.uid() or (select public.nn_is_admin()),
         coalesce(pr.exp, 0)::bigint, coalesce(pr.role, 'user')::text, c.reply_to, c.root_id,
         (select public.nn_uname(p.user_id) from public.nn_chapter_comments p where p.id = c.reply_to and not p.hidden),
         (select count(*) from public.nn_chapter_comments r where r.root_id = c.id and not r.hidden),
         (select count(*) from public.nn_chapter_comment_likes l where l.comment_id = c.id),
         exists (select 1 from public.nn_chapter_comment_likes l where l.comment_id = c.id and l.user_id = auth.uid())
  from public.nn_chapter_comments c left join public.profiles pr on pr.id = c.user_id
  where c.id = any (p_ids);
$$;

create or replace function public.nn_chapter_comment_list(p_source text, p_comic text, p_chapter text, p_before bigint default null, p_limit integer default 30)
returns json language sql stable security definer set search_path to 'public' as $$
  select coalesce(json_agg(x order by x.id desc), '[]'::json) from public.nn_chapter_comment_rows(array(
    select c.id from public.nn_chapter_comments c
    where (select public.nn_has_keypass())
      and c.source = p_source and c.comic_id = p_comic and c.chapter_id = p_chapter and c.root_id is null and not c.hidden
      and (p_before is null or c.id < p_before)
    order by c.id desc limit least(greatest(coalesce(p_limit, 30), 1), 50))) x;
$$;

create or replace function public.nn_chapter_comment_replies(p_root bigint)
returns json language sql stable security definer set search_path to 'public' as $$
  select coalesce(json_agg(x order by x.id), '[]'::json) from public.nn_chapter_comment_rows(array(
    select c.id from public.nn_chapter_comments c join public.nn_chapter_comments r on r.id = c.root_id and not r.hidden
    where (select public.nn_has_keypass()) and c.root_id = p_root and not c.hidden
    order by c.id limit 300)) x;
$$;

-- batas komentar dicatat terpisah, supaya menghapus komentar tidak mengembalikan jatahnya
create table if not exists public.nn_chapter_comment_rate (
  user_id uuid primary key references auth.users (id) on delete cascade,
  last_at timestamptz not null, hour_at timestamptz not null, n integer not null
);
alter table public.nn_chapter_comment_rate enable row level security;
revoke all on public.nn_chapter_comment_rate from public, anon, authenticated;

create or replace function public.nn_chapter_comment_add(
  p_source text, p_comic text, p_chapter text, p_body text, p_spoiler boolean default false, p_title text default null, p_cover text default null,
  p_reply bigint default null, p_image text default null, p_iw integer default null, p_ih integer default null)
returns json language plpgsql security definer set search_path to 'public' as $$
declare uid uuid := auth.uid(); v_id bigint; v_last timestamptz; v_hour int; v_owner uuid; v_root bigint;
  v_cover text := public.nn_cover_clean(p_cover);
  v_title text := nullif(btrim(left(regexp_replace(coalesce(p_title, ''), '[[:cntrl:]]', '', 'g'), 300)), '');
  v_body text := left(btrim(coalesce(p_body, '')), 300);
begin
  if uid is null then raise exception 'login'; end if;
  if not public.nn_has_keypass() then return json_build_object('error', 'Butuh keypass untuk berkomentar'); end if;
  if not public.nn_chapter_ref_ok(p_source, p_comic, p_chapter) then return json_build_object('error', 'Chapter tidak sah'); end if;
  perform pg_advisory_xact_lock(hashtextextended('nnchcmt:' || uid::text, 0));
  -- dicatat terpisah dari komentarnya, supaya kirim lalu hapus tidak mengosongkan hitungan
  select t.last_at, case when t.hour_at > now() - interval '1 hour' then t.n else 0 end into v_last, v_hour
  from public.nn_chapter_comment_rate t where t.user_id = uid;
  if v_last > now() - interval '5 seconds' then return json_build_object('error', 'Tunggu sebentar sebelum berkomentar lagi'); end if;
  if v_hour >= 20 then return json_build_object('error', 'Terlalu banyak komentar, coba lagi nanti'); end if;
  if p_image is not null and (p_image !~ '^k/[0-9a-f-]{36}/[0-9a-f-]{36}\.webp$' or split_part(p_image, '/', 2) <> uid::text) then
    return json_build_object('error', 'Foto tidak sah');
  end if;
  if v_body = '' and p_image is null then return json_build_object('error', 'Komentar kosong'); end if;
  if p_reply is not null then                                    -- balasan harus ke komentar di chapter yang sama
    select user_id, coalesce(root_id, id) into v_owner, v_root from public.nn_chapter_comments
    where id = p_reply and source = p_source and comic_id = p_comic and chapter_id = p_chapter and not hidden;
    if not found then return json_build_object('error', 'Komentar yang dibalas sudah dihapus'); end if;
  end if;
  insert into public.nn_chapter_comments (user_id, source, comic_id, chapter_id, body, spoiler, comic_title, comic_cover, reply_to, root_id, image_key, image_w, image_h)
  values (uid, p_source, p_comic, p_chapter, v_body, coalesce(p_spoiler, false), v_title, v_cover, p_reply, v_root,
          p_image, case when p_image is not null then least(greatest(coalesce(p_iw, 0), 0), 10000) end,
          case when p_image is not null then least(greatest(coalesce(p_ih, 0), 0), 10000) end)
  returning id into v_id;
  insert into public.nn_chapter_comment_rate as t (user_id, last_at, hour_at, n) values (uid, now(), now(), 1)
  on conflict (user_id) do update set last_at = now(),
    n = case when t.hour_at > now() - interval '1 hour' then t.n + 1 else 1 end,
    hour_at = case when t.hour_at > now() - interval '1 hour' then t.hour_at else now() end;
  -- kabari pemilik komentar yang dibalas lewat lonceng Ninokuu (ketuk = buka komiknya); isi spoiler tidak dibocorkan
  if v_owner is not null and v_owner <> uid and public.nn_notify_gate(uid, v_owner) then
    insert into public.notifications (user_id, title, body, cover, source, comic_id, chapter, link)
    values (v_owner, left(coalesce(public.nn_uname(uid), 'Seseorang') || ' membalas komentarmu', 200),
            left(coalesce(v_title, 'Komik') || ' · Ch. ' || p_chapter || ': ' || case when coalesce(p_spoiler, false) then 'Balasan berisi spoiler'
              when v_body = '' then 'Mengirim foto' else v_body end, 500),
            v_cover, p_source, p_comic, p_chapter,
            left('#/detail/' || p_source || '/' || replace(replace(replace(p_comic, '%', '%25'), '?', '%3F'), '#', '%23'), 600));
  end if;
  return json_build_object('id', v_id);
end;
$$;

create or replace function public.nn_chapter_comment_delete(p_id bigint)
returns void language sql security definer set search_path to 'public' as $$
  delete from public.nn_chapter_comments where id = p_id and (user_id = auth.uid() or public.nn_is_admin());
$$;

create or replace function public.nn_chapter_comment_like(p_id bigint, p_on boolean)
returns json language plpgsql security definer set search_path to 'public' as $$
declare uid uuid := auth.uid();
begin
  if uid is null then raise exception 'Masuk dulu untuk menyukai komentar.'; end if;
  if not public.nn_has_keypass() then raise exception 'Butuh keypass untuk menyukai komentar.'; end if;
  if coalesce(p_on, false) then
    if not exists (select 1 from public.nn_chapter_comments where id = p_id and not hidden) then raise exception 'Komentarnya sudah dihapus.'; end if;
    perform pg_advisory_xact_lock(hashtextextended('nnchclike:' || uid::text, 0));
    if not exists (select 1 from public.nn_chapter_comment_likes where comment_id = p_id and user_id = uid)
       and (select count(*) from public.nn_chapter_comment_likes where user_id = uid) >= 10000 then
      raise exception 'Batas suka komentar tercapai.';
    end if;
    insert into public.nn_chapter_comment_likes (comment_id, user_id) values (p_id, uid) on conflict do nothing;
  else
    delete from public.nn_chapter_comment_likes where comment_id = p_id and user_id = uid;
  end if;
  return json_build_object('liked', coalesce(p_on, false), 'likes', (select count(*) from public.nn_chapter_comment_likes where comment_id = p_id));
end;
$$;

-- ketuk nama di komentar chapter membuka profilnya: sama seperti semula, ditambah jenis 'komik'
create or replace function public.nn_author_uid(p_kind text, p_id bigint)
returns uuid language sql stable security definer set search_path to 'public' as $$
  select case when auth.uid() is null then null
    when p_kind = 'chat' then (select c.user_id from public.nn_chat c where c.id = p_id)
    when p_kind = 'comment' then (select c.user_id from public.nn_comments c where c.id = p_id and not c.hidden)
    when p_kind = 'komik' then (select c.user_id from public.nn_chapter_comments c where c.id = p_id and not c.hidden)
    else null end;
$$;

-- ---------------------------------------------------------------------------------------------------------------- izin
revoke all on function public.nn_chapter_ref_ok(text, text, text), public.nn_chapter_social_json(text, text, text), public.nn_chapter_comment_rows(bigint[])
  from public, anon, authenticated;
revoke all on function public.nn_chapter_social(text, text, text), public.nn_chapter_react(text, text, text, text),
  public.nn_chapter_comment_list(text, text, text, bigint, integer), public.nn_chapter_comment_replies(bigint),
  public.nn_chapter_comment_add(text, text, text, text, boolean, text, text, bigint, text, integer, integer),
  public.nn_chapter_comment_delete(bigint), public.nn_chapter_comment_like(bigint, boolean), public.nn_author_uid(text, bigint)
  from public, anon;
grant execute on function public.nn_chapter_social(text, text, text), public.nn_chapter_react(text, text, text, text),
  public.nn_chapter_comment_list(text, text, text, bigint, integer), public.nn_chapter_comment_replies(bigint),
  public.nn_chapter_comment_add(text, text, text, text, boolean, text, text, bigint, text, integer, integer),
  public.nn_chapter_comment_delete(bigint), public.nn_chapter_comment_like(bigint, boolean), public.nn_author_uid(text, bigint)
  to authenticated;

commit;

notify pgrst, 'reload schema';

-- Untuk membatalkan (reaksi dan komentar chapter ikut hilang): drop table public.nn_chapter_comment_likes, public.nn_chapter_comments,
-- public.nn_chapter_reactions; lalu hapus fungsi public.nn_chapter_*. Fungsi nn_author_uid boleh dibiarkan (ganti isi 'komik' dengan null).
