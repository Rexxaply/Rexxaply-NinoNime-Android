-- Panel Admin (Kosmetik v2.0): pencarian pengguna khusus staf untuk fitur "Grant Item".
-- Jalankan SETELAH nn-cosmetics-v2.sql (butuh nn_is_staff()). Aman diulang. Hanya membaca; tidak mengubah data.
--
-- nn_staff_find_user(p_query): cari berdasarkan UUID persis atau potongan username / nama tampilan (min. 2 karakter, maks. 10 hasil).
-- Hanya mengembalikan user_id, username, display_name, role: TANPA email atau data pribadi lain.
-- Pemanggil non-staf → galat 42501 (kebijakan RLS tidak dilewati tanpa pengecekan staf: fungsi security definer ini memeriksanya sendiri).

create or replace function public.nn_staff_find_user(p_query text)
returns json language plpgsql stable security definer set search_path = '' as $$
declare q text := btrim(coalesce(p_query, '')); uid uuid; res json;
begin
  if not public.nn_is_staff() then raise exception 'Khusus staf.' using errcode = '42501'; end if;
  if char_length(q) < 2 or char_length(q) > 64 then
    return json_build_object('ok', false, 'error', 'Ketik minimal 2 karakter.');
  end if;
  begin uid := q::uuid; exception when others then uid := null; end;

  select coalesce(json_agg(y order by y.username nulls last), '[]'::json) into res from (
    select u.id as user_id, np.username, np.display_name, coalesce(p.role, 'user') as role
    from auth.users u
    left join public.nn_profiles np on np.user_id = u.id
    left join public.profiles p on p.id = u.id
    where uid is not null and u.id = uid
    union
    select np.user_id, np.username, np.display_name, coalesce(p.role, 'user')
    from public.nn_profiles np
    left join public.profiles p on p.id = np.user_id
    where np.user_id is not null
      and (strpos(lower(coalesce(np.username, '')), lower(q)) > 0 or strpos(lower(coalesce(np.display_name, '')), lower(q)) > 0)
    limit 10
  ) y;
  return json_build_object('ok', true, 'users', res);
end;
$$;

revoke all on function public.nn_staff_find_user(text) from public, anon, authenticated;
grant execute on function public.nn_staff_find_user(text) to authenticated;
