alter table public.post_comments
  add column if not exists parent_id uuid references public.post_comments(id) on delete cascade;

create index if not exists idx_post_comments_parent_id on public.post_comments(parent_id);
create index if not exists idx_post_comments_post_created on public.post_comments(post_id, created_at asc);
