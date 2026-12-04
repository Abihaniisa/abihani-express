-- Safe alignment migration for existing Abihani Express tables

alter table public.profiles
  add column if not exists handle text,
  add column if not exists bio text not null default '',
  add column if not exists avatar_url text not null default '',
  add column if not exists cover_url text not null default '';

create unique index if not exists profiles_handle_unique_idx
  on public.profiles (lower(handle))
  where handle is not null and length(trim(handle)) > 0;

alter table public.posts
  add column if not exists media_path text not null default '',
  add column if not exists is_product boolean not null default true,
  add column if not exists shares_count integer not null default 0,
  add column if not exists reposted_from_post_id uuid references public.posts(id) on delete set null;

create or replace view public.ranked_feed_posts as
select
  p.id,
  p.seller_id,
  p.reposted_from_post_id,
  p.title,
  p.description,
  p.price_ngn,
  p.category,
  p.media_url,
  p.media_path,
  p.media_type,
  p.whatsapp_number,
  p.likes_count,
  p.views_count,
  p.whatsapp_clicks,
  p.shares_count,
  p.is_product,
  p.is_active,
  p.created_at,
  pr.display_name as seller_name,
  coalesce(nullif(pr.handle, ''), split_part(pr.email, '@', 1)) as seller_handle,
  pr.avatar_url as seller_avatar_url,
  pr.is_verified_seller,
  pr.role as seller_role,
  (
    (p.likes_count * 1.5) +
    (p.shares_count * 3.0) +
    (p.whatsapp_clicks * 2.5) +
    (p.views_count * 0.15)
  ) / power(greatest(extract(epoch from (now() - p.created_at)) / 3600.0, 0.0) + 2.0, 1.15) as virality_score
from public.posts p
join public.profiles pr on pr.id = p.seller_id
where p.is_active = true;
