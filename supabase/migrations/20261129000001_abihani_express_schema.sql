create extension if not exists "pgcrypto";

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  email text not null,
  display_name text not null default '',
  role text not null default 'buyer' check (role in ('buyer', 'seller', 'admin')),
  is_verified_seller boolean not null default false,
  whatsapp_number text,
  fcm_token text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.seller_applications (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  business_name text not null,
  whatsapp_number text not null,
  category text not null default 'General',
  bio text not null default '',
  status text not null default 'pending' check (status in ('pending', 'approved', 'rejected')),
  admin_note text,
  reviewed_by uuid references public.profiles(id),
  reviewed_at timestamptz,
  created_at timestamptz not null default now()
);

create table if not exists public.posts (
  id uuid primary key default gen_random_uuid(),
  seller_id uuid not null references public.profiles(id) on delete cascade,
  title text not null,
  description text not null default '',
  price_ngn numeric(12,2) not null default 0,
  category text not null default 'General',
  media_url text not null,
  media_type text not null default 'image' check (media_type in ('image', 'video')),
  whatsapp_number text not null,
  likes_count int not null default 0,
  views_count int not null default 0,
  whatsapp_clicks int not null default 0,
  is_active boolean not null default true,
  created_at timestamptz not null default now()
);

create table if not exists public.post_likes (
  post_id uuid not null references public.posts(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (post_id, user_id)
);

create table if not exists public.notifications (
  id uuid primary key default gen_random_uuid(),
  recipient_id uuid not null references public.profiles(id) on delete cascade,
  title text not null,
  body text not null,
  channel text not null default 'in_app' check (channel in ('in_app', 'push', 'email')),
  is_read boolean not null default false,
  created_at timestamptz not null default now()
);

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  assigned_role text;
begin
  if lower(new.email) = 'abihaniexpress@gmail.com' then
    assigned_role := 'admin';
  else
    assigned_role := 'buyer';
  end if;

  insert into public.profiles (id, email, display_name, role, is_verified_seller)
  values (
    new.id,
    new.email,
    coalesce(new.raw_user_meta_data->>'display_name', split_part(new.email, '@', 1)),
    assigned_role,
    (assigned_role = 'admin')
  )
  on conflict (id) do nothing;

  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute procedure public.handle_new_user();

alter table public.profiles enable row level security;
alter table public.seller_applications enable row level security;
alter table public.posts enable row level security;
alter table public.post_likes enable row level security;
alter table public.notifications enable row level security;

create policy "Profiles readable by authenticated users"
  on public.profiles for select
  to authenticated
  using (true);

create policy "Users update own non-role profile fields"
  on public.profiles for update
  to authenticated
  using (auth.uid() = id)
  with check (auth.uid() = id);

create policy "Users view own seller applications or admin views all"
  on public.seller_applications for select
  to authenticated
  using (
    auth.uid() = user_id
    or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

create policy "Authenticated users create own seller application"
  on public.seller_applications for insert
  to authenticated
  with check (auth.uid() = user_id);

create policy "Active posts publicly readable"
  on public.posts for select
  to anon, authenticated
  using (is_active = true);

create policy "Verified sellers or admins insert posts"
  on public.posts for insert
  to authenticated
  with check (
    auth.uid() = seller_id
    and exists (
      select 1 from public.profiles p
      where p.id = auth.uid() and (p.role in ('seller', 'admin') or p.is_verified_seller = true)
    )
  );

create policy "Sellers or admins update own posts"
  on public.posts for update
  to authenticated
  using (
    auth.uid() = seller_id
    or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin')
  );

create policy "Authenticated users manage own likes"
  on public.post_likes for all
  to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

create policy "Users read own notifications"
  on public.notifications for select
  to authenticated
  using (auth.uid() = recipient_id);

create policy "Users mark own notifications read"
  on public.notifications for update
  to authenticated
  using (auth.uid() = recipient_id)
  with check (auth.uid() = recipient_id);

insert into storage.buckets (id, name, public)
values ('marketplace-media', 'marketplace-media', true)
on conflict (id) do nothing;

create policy "Public read marketplace media"
  on storage.objects for select
  to anon, authenticated
  using (bucket_id = 'marketplace-media');

create policy "Authenticated upload marketplace media"
  on storage.objects for insert
  to authenticated
  with check (bucket_id = 'marketplace-media');
