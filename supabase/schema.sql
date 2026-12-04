-- Profiles & unified account model (approved sellers get is_verified_seller + whatsapp_number)
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  email text not null,
  full_name text not null default '',
  handle text unique not null,
  bio text not null default '',
  avatar_url text not null default '',
  cover_url text not null default '',
  is_verified_seller boolean not null default false,
  seller_badge_status text not null default 'none', -- none | pending | approved | rejected
  whatsapp_number text not null default '',
  followers_count integer not null default 0,
  following_count integer not null default 0,
  created_at timestamptz not null default now()
);

-- Unified posts: supports both product listings (is_product = true) and social posts (is_product = false)
create table if not exists public.posts (
  id uuid primary key default gen_random_uuid(),
  author_id uuid not null references public.profiles(id) on delete cascade,
  reposted_from_post_id uuid references public.posts(id) on delete set null,
  title text not null,
  caption text not null default '',
  media_url text not null,
  media_path text not null, -- exact storage path inside 'media' bucket for clean deletion
  media_type text not null default 'image', -- image | video
  is_product boolean not null default false,
  price_ngn bigint,
  location text,
  likes_count integer not null default 0,
  comments_count integer not null default 0,
  shares_count integer not null default 0,
  saves_count integer not null default 0,
  created_at timestamptz not null default now()
);

create table if not exists public.post_likes (
  post_id uuid not null references public.posts(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (post_id, user_id)
);

create table if not exists public.post_saves (
  post_id uuid not null references public.posts(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (post_id, user_id)
);

create table if not exists public.post_comments (
  id uuid primary key default gen_random_uuid(),
  post_id uuid not null references public.posts(id) on delete cascade,
  author_id uuid not null references public.profiles(id) on delete cascade,
  body text not null,
  created_at timestamptz not null default now()
);

create table if not exists public.follows (
  follower_id uuid not null references public.profiles(id) on delete cascade,
  following_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (follower_id, following_id)
);

create table if not exists public.activities (
  id uuid primary key default gen_random_uuid(),
  recipient_id uuid not null references public.profiles(id) on delete cascade,
  actor_id uuid references public.profiles(id) on delete set null,
  kind text not null, -- like | comment | share | follow | order | seller_badge
  title text not null,
  subtitle text not null,
  amount_ngn bigint,
  status_label text,
  target_id text,
  is_read boolean not null default false,
  created_at timestamptz not null default now()
);

-- Clean, non-overcomplicated virality / engagement ranking query
-- Score weights: likes (1), comments (2.5), shares (3), saves (2), divided by age in hours + 2
create or replace view public.ranked_feed_posts as
select
  p.*,
  pr.full_name as seller_name,
  pr.handle as seller_handle,
  pr.avatar_url as seller_avatar_url,
  pr.is_verified_seller,
  pr.whatsapp_number as seller_whatsapp,
  (
    (p.likes_count * 1.0) +
    (p.comments_count * 2.5) +
    (p.shares_count * 3.0) +
    (p.saves_count * 2.0)
  ) / power(greatest(extract(epoch from (now() - p.created_at)) / 3600.0, 0.0) + 2.0, 1.15) as virality_score
from public.posts p
join public.profiles pr on pr.id = p.author_id;

-- Enable RLS
alter table public.profiles enable row level security;
alter table public.posts enable row level security;
alter table public.post_likes enable row level security;
alter table public.post_saves enable row level security;
alter table public.post_comments enable row level security;
alter table public.follows enable row level security;
alter table public.activities enable row level security;

-- Policies
create policy "Public profiles readable" on public.profiles for select using (true);
create policy "Users update own profile" on public.profiles for update using (auth.uid() = id);
create policy "Users insert own profile" on public.profiles for insert with check (auth.uid() = id);

create policy "Posts readable by everyone" on public.posts for select using (true);
create policy "Authenticated users insert own posts" on public.posts for insert with check (auth.uid() = author_id);
create policy "Authors update own posts" on public.posts for update using (auth.uid() = author_id);
create policy "Authors delete own posts" on public.posts for delete using (auth.uid() = author_id);

create policy "Likes readable" on public.post_likes for select using (true);
create policy "Manage own likes" on public.post_likes for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

create policy "Saves readable" on public.post_saves for select using (true);
create policy "Manage own saves" on public.post_saves for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

create policy "Comments readable" on public.post_comments for select using (true);
create policy "Authenticated users insert comments" on public.post_comments for insert with check (auth.uid() = author_id);
create policy "Authors delete own comments" on public.post_comments for delete using (auth.uid() = author_id);

create policy "Follows readable" on public.follows for select using (true);
create policy "Manage own follows" on public.follows for all using (auth.uid() = follower_id) with check (auth.uid() = follower_id);

create policy "Users read own activities" on public.activities for select using (auth.uid() = recipient_id);
create policy "Users update own activities" on public.activities for update using (auth.uid() = recipient_id);
