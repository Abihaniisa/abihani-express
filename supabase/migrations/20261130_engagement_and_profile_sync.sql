-- Auto-create profile row on auth.users insert
create or replace function public.handle_new_auth_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  base_handle text;
  final_handle text;
  display_val text;
begin
  display_val := coalesce(
    nullif(trim(new.raw_user_meta_data->>'display_name'), ''),
    split_part(coalesce(new.email, 'user'), '@', 1)
  );
  base_handle := regexp_replace(lower(split_part(coalesce(new.email, 'user'), '@', 1)), '[^a-z0-9_]', '', 'g');
  if length(base_handle) < 3 then
    base_handle := 'user_' || substr(replace(new.id::text, '-', ''), 1, 6);
  end if;
  final_handle := base_handle || '_' || substr(replace(new.id::text, '-', ''), 1, 4);

  insert into public.profiles (id, email, display_name, handle, role)
  values (
    new.id,
    coalesce(new.email, ''),
    display_val,
    final_handle,
    'buyer'
  )
  on conflict (id) do nothing;

  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_auth_user();

-- Keep posts.likes_count accurate and emit activity on like
create or replace function public.handle_post_like_change()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  target_post_id uuid;
  post_owner_id uuid;
  post_title text;
  liker_name text;
begin
  if tg_op = 'INSERT' then
    target_post_id := new.post_id;
    update public.posts
      set likes_count = greatest(likes_count + 1, 0)
      where id = target_post_id
      returning seller_id, title into post_owner_id, post_title;

    if post_owner_id is not null and post_owner_id <> new.user_id then
      select coalesce(nullif(display_name, ''), split_part(email, '@', 1), 'Someone')
        into liker_name
        from public.profiles where id = new.user_id;

      insert into public.activities (recipient_id, actor_id, kind, title, subtitle, target_id)
      values (
        post_owner_id,
        new.user_id,
        'like',
        liker_name || ' liked your post',
        post_title,
        target_post_id::text
      );
    end if;
    return new;
  elsif tg_op = 'DELETE' then
    target_post_id := old.post_id;
    update public.posts
      set likes_count = greatest(likes_count - 1, 0)
      where id = target_post_id;
    return old;
  end if;
  return null;
end;
$$;

drop trigger if exists trg_post_like_change on public.post_likes;
create trigger trg_post_like_change
  after insert or delete on public.post_likes
  for each row execute function public.handle_post_like_change();

-- Ensure RLS policies exist safely for comments, saves, likes, and activities
alter table public.post_comments enable row level security;
alter table public.post_saves enable row level security;
alter table public.post_likes enable row level security;
alter table public.activities enable row level security;

do $$
begin
  if not exists (
    select 1 from pg_policies where schemaname = 'public' and tablename = 'post_comments' and policyname = 'Comments publicly readable'
  ) then
    create policy "Comments publicly readable" on public.post_comments for select using (true);
  end if;

  if not exists (
    select 1 from pg_policies where schemaname = 'public' and tablename = 'post_comments' and policyname = 'Authenticated users insert own comments'
  ) then
    create policy "Authenticated users insert own comments" on public.post_comments
      for insert to authenticated with check (auth.uid() = author_id);
  end if;

  if not exists (
    select 1 from pg_policies where schemaname = 'public' and tablename = 'post_comments' and policyname = 'Users delete own comments'
  ) then
    create policy "Users delete own comments" on public.post_comments
      for delete to authenticated using (auth.uid() = author_id);
  end if;

  if not exists (
    select 1 from pg_policies where schemaname = 'public' and tablename = 'post_saves' and policyname = 'Authenticated users manage own saves'
  ) then
    create policy "Authenticated users manage own saves" on public.post_saves
      for all to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id);
  end if;

  if not exists (
    select 1 from pg_policies where schemaname = 'public' and tablename = 'activities' and policyname = 'Users read own activities'
  ) then
    create policy "Users read own activities" on public.activities
      for select to authenticated using (auth.uid() = recipient_id);
  end if;
end $$;
