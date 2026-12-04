drop policy if exists "Verified sellers or admins insert posts" on public.posts;
drop policy if exists "Authenticated users insert own posts" on public.posts;

create policy "Authenticated users insert own posts"
  on public.posts
  for insert
  to authenticated
  with check (auth.uid() = seller_id);
