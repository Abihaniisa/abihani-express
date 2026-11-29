CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE IF NOT EXISTS public.profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    email TEXT NOT NULL UNIQUE,
    full_name TEXT NOT NULL DEFAULT '',
    username TEXT UNIQUE,
    bio TEXT NOT NULL DEFAULT '',
    avatar_url TEXT,
    profile_location TEXT NOT NULL DEFAULT '',
    whatsapp_number TEXT NOT NULL DEFAULT '',
    is_seller_approved BOOLEAN NOT NULL DEFAULT FALSE,
    is_admin BOOLEAN NOT NULL DEFAULT FALSE,
    is_suspended BOOLEAN NOT NULL DEFAULT FALSE,
    fcm_token TEXT,
    followers_count INTEGER NOT NULL DEFAULT 0 CHECK (followers_count >= 0),
    following_count INTEGER NOT NULL DEFAULT 0 CHECK (following_count >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE OR REPLACE FUNCTION public.is_admin_user(target_uid UUID DEFAULT auth.uid())
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.profiles p
        WHERE p.id = target_uid
          AND p.is_suspended = FALSE
          AND (p.is_admin = TRUE OR LOWER(p.email) = 'abihaniexpress@gmail.com')
    );
$$;

CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_email TEXT := COALESCE(NEW.email, '');
    v_is_founder BOOLEAN := (LOWER(v_email) = 'abihaniexpress@gmail.com');
    v_base_username TEXT := COALESCE(
        NULLIF(REGEXP_REPLACE(LOWER(SPLIT_PART(v_email, '@', 1)), '[^a-z0-9_]', '_', 'g'), ''),
        'user'
    ) || '_' || SUBSTRING(REPLACE(NEW.id::TEXT, '-', ''), 1, 6);
BEGIN
    INSERT INTO public.profiles (
        id,
        email,
        full_name,
        username,
        is_admin,
        is_seller_approved
    )
    VALUES (
        NEW.id,
        v_email,
        COALESCE(NEW.raw_user_meta_data->>'full_name', SPLIT_PART(v_email, '@', 1)),
        v_base_username,
        v_is_founder,
        v_is_founder
    )
    ON CONFLICT (id) DO UPDATE
    SET email = EXCLUDED.email,
        is_admin = (public.profiles.is_admin OR EXCLUDED.is_admin),
        is_seller_approved = (public.profiles.is_seller_approved OR EXCLUDED.is_seller_approved),
        updated_at = NOW();

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION public.handle_new_user();

CREATE TABLE IF NOT EXISTS public.seller_applications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL UNIQUE REFERENCES public.profiles(id) ON DELETE CASCADE,
    business_name TEXT NOT NULL,
    whatsapp_number TEXT NOT NULL,
    product_location TEXT NOT NULL,
    category_focus TEXT NOT NULL DEFAULT 'General',
    pitch_notes TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'approved', 'rejected')),
    reviewer_notes TEXT,
    reviewed_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.posts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    author_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    media_type TEXT NOT NULL CHECK (media_type IN ('photo', 'video')),
    media_urls TEXT[] NOT NULL CHECK (
        (media_type = 'photo' AND array_length(media_urls, 1) >= 1 AND array_length(media_urls, 1) <= 5)
        OR
        (media_type = 'video' AND array_length(media_urls, 1) = 1)
    ),
    video_duration_sec INTEGER CHECK (video_duration_sec IS NULL OR video_duration_sec > 0),
    product_name TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    price_amount NUMERIC(12, 2) NOT NULL CHECK (price_amount >= 0),
    currency_code TEXT NOT NULL DEFAULT 'NGN',
    product_location TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'General',
    share_slug TEXT NOT NULL UNIQUE DEFAULT SUBSTRING(REPLACE(gen_random_uuid()::TEXT, '-', ''), 1, 10),
    likes_count INTEGER NOT NULL DEFAULT 0 CHECK (likes_count >= 0),
    comments_count INTEGER NOT NULL DEFAULT 0 CHECK (comments_count >= 0),
    shares_count INTEGER NOT NULL DEFAULT 0 CHECK (shares_count >= 0),
    views_count INTEGER NOT NULL DEFAULT 0 CHECK (views_count >= 0),
    avg_watch_ms BIGINT NOT NULL DEFAULT 0 CHECK (avg_watch_ms >= 0),
    completion_rate REAL NOT NULL DEFAULT 0.0 CHECK (completion_rate >= 0.0 AND completion_rate <= 1.0),
    is_hidden BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.follows (
    follower_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    following_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (follower_id, following_id),
    CONSTRAINT no_self_follow CHECK (follower_id <> following_id)
);

CREATE TABLE IF NOT EXISTS public.post_likes (
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    post_id UUID NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, post_id)
);

CREATE TABLE IF NOT EXISTS public.post_comments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    post_id UUID NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    content TEXT NOT NULL CHECK (char_length(TRIM(content)) > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.engagement_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    post_id UUID NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    user_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    event_type TEXT NOT NULL CHECK (event_type IN ('impression', 'view', 'watch_session', 'share', 'whatsapp_click')),
    watch_duration_ms INTEGER NOT NULL DEFAULT 0 CHECK (watch_duration_ms >= 0),
    completed_video BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    actor_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    notif_type TEXT NOT NULL CHECK (
        notif_type IN ('like', 'comment', 'follow', 'followed_post', 'seller_application', 'moderation', 'system')
    ),
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    target_post_id UUID REFERENCES public.posts(id) ON DELETE CASCADE,
    target_user_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.moderation_reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    reported_user_id UUID REFERENCES public.profiles(id) ON DELETE CASCADE,
    reported_post_id UUID REFERENCES public.posts(id) ON DELETE CASCADE,
    reason TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'resolved', 'dismissed')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_posts_created_at_desc ON public.posts (created_at DESC) WHERE is_hidden = FALSE;
CREATE INDEX IF NOT EXISTS idx_posts_author_id ON public.posts (author_id);
CREATE INDEX IF NOT EXISTS idx_posts_product_location ON public.posts (LOWER(product_location));
CREATE INDEX IF NOT EXISTS idx_posts_category ON public.posts (LOWER(category));
CREATE INDEX IF NOT EXISTS idx_posts_price_amount ON public.posts (price_amount);
CREATE INDEX IF NOT EXISTS idx_follows_follower ON public.follows (follower_id);
CREATE INDEX IF NOT EXISTS idx_follows_following ON public.follows (following_id);
CREATE INDEX IF NOT EXISTS idx_post_comments_post_created ON public.post_comments (post_id, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_engagement_post_created ON public.engagement_events (post_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_recipient_created ON public.notifications (recipient_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_seller_applications_status ON public.seller_applications (status, created_at DESC);

CREATE OR REPLACE FUNCTION public.sync_follow_counts()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        UPDATE public.profiles SET following_count = following_count + 1 WHERE id = NEW.follower_id;
        UPDATE public.profiles SET followers_count = followers_count + 1 WHERE id = NEW.following_id;
        INSERT INTO public.notifications (recipient_id, actor_id, notif_type, title, body, target_user_id)
        SELECT
            NEW.following_id,
            NEW.follower_id,
            'follow',
            'New Follower',
            COALESCE(NULLIF(p.full_name, ''), p.username, 'Someone') || ' started following you.',
            NEW.follower_id
        FROM public.profiles p WHERE p.id = NEW.follower_id;
        RETURN NEW;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE public.profiles SET following_count = GREATEST(0, following_count - 1) WHERE id = OLD.follower_id;
        UPDATE public.profiles SET followers_count = GREATEST(0, followers_count - 1) WHERE id = OLD.following_id;
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_follow_counts ON public.follows;
CREATE TRIGGER trg_sync_follow_counts
    AFTER INSERT OR DELETE ON public.follows
    FOR EACH ROW EXECUTE FUNCTION public.sync_follow_counts();

CREATE OR REPLACE FUNCTION public.sync_like_counts()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        UPDATE public.posts SET likes_count = likes_count + 1 WHERE id = NEW.post_id;
        INSERT INTO public.notifications (recipient_id, actor_id, notif_type, title, body, target_post_id, target_user_id)
        SELECT
            po.author_id,
            NEW.user_id,
            'like',
            'New Like',
            COALESCE(NULLIF(pr.full_name, ''), pr.username, 'Someone') || ' liked "' || po.product_name || '".',
            po.id,
            NEW.user_id
        FROM public.posts po
        JOIN public.profiles pr ON pr.id = NEW.user_id
        WHERE po.id = NEW.post_id AND po.author_id <> NEW.user_id;
        RETURN NEW;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE public.posts SET likes_count = GREATEST(0, likes_count - 1) WHERE id = OLD.post_id;
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_like_counts ON public.post_likes;
CREATE TRIGGER trg_sync_like_counts
    AFTER INSERT OR DELETE ON public.post_likes
    FOR EACH ROW EXECUTE FUNCTION public.sync_like_counts();

CREATE OR REPLACE FUNCTION public.sync_comment_counts()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        UPDATE public.posts SET comments_count = comments_count + 1 WHERE id = NEW.post_id;
        INSERT INTO public.notifications (recipient_id, actor_id, notif_type, title, body, target_post_id, target_user_id)
        SELECT
            po.author_id,
            NEW.user_id,
            'comment',
            'New Comment',
            COALESCE(NULLIF(pr.full_name, ''), pr.username, 'Someone') || ' commented on "' || po.product_name || '".',
            po.id,
            NEW.user_id
        FROM public.posts po
        JOIN public.profiles pr ON pr.id = NEW.user_id
        WHERE po.id = NEW.post_id AND po.author_id <> NEW.user_id;
        RETURN NEW;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE public.posts SET comments_count = GREATEST(0, comments_count - 1) WHERE id = OLD.post_id;
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_comment_counts ON public.post_comments;
CREATE TRIGGER trg_sync_comment_counts
    AFTER INSERT OR DELETE ON public.post_comments
    FOR EACH ROW EXECUTE FUNCTION public.sync_comment_counts();

CREATE OR REPLACE FUNCTION public.notify_followers_on_new_post()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_seller_name TEXT;
BEGIN
    IF NEW.is_hidden = TRUE THEN
        RETURN NEW;
    END IF;

    SELECT COALESCE(NULLIF(full_name, ''), username, 'A seller')
    INTO v_seller_name
    FROM public.profiles
    WHERE id = NEW.author_id;

    INSERT INTO public.notifications (recipient_id, actor_id, notif_type, title, body, target_post_id, target_user_id)
    SELECT
        f.follower_id,
        NEW.author_id,
        'followed_post',
        'New Listing from ' || v_seller_name,
        NEW.product_name || ' — ' || NEW.currency_code || ' ' || TO_CHAR(NEW.price_amount, 'FM999,999,990.00'),
        NEW.id,
        NEW.author_id
    FROM public.follows f
    WHERE f.following_id = NEW.author_id;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_followers_on_new_post ON public.posts;
CREATE TRIGGER trg_notify_followers_on_new_post
    AFTER INSERT ON public.posts
    FOR EACH ROW EXECUTE FUNCTION public.notify_followers_on_new_post();

CREATE OR REPLACE FUNCTION public.update_post_watch_metrics()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_total_views INTEGER;
    v_avg_watch BIGINT;
    v_comp_rate REAL;
BEGIN
    IF NEW.event_type = 'share' THEN
        UPDATE public.posts SET shares_count = shares_count + 1 WHERE id = NEW.post_id;
        RETURN NEW;
    ELSIF NEW.event_type IN ('view', 'watch_session') THEN
        SELECT
            COUNT(*)::INTEGER,
            COALESCE(AVG(watch_duration_ms)::BIGINT, 0),
            COALESCE(AVG(CASE WHEN completed_video THEN 1.0 ELSE 0.0 END)::REAL, 0.0)
        INTO v_total_views, v_avg_watch, v_comp_rate
        FROM public.engagement_events
        WHERE post_id = NEW.post_id AND event_type IN ('view', 'watch_session');

        UPDATE public.posts
        SET views_count = GREATEST(views_count, v_total_views),
            avg_watch_ms = v_avg_watch,
            completion_rate = v_comp_rate
        WHERE id = NEW.post_id;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_update_post_watch_metrics ON public.engagement_events;
CREATE TRIGGER trg_update_post_watch_metrics
    AFTER INSERT ON public.engagement_events
    FOR EACH ROW EXECUTE FUNCTION public.update_post_watch_metrics();

ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.seller_applications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.posts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.follows ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.post_likes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.post_comments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.engagement_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.moderation_reports ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS profiles_select_public ON public.profiles;
CREATE POLICY profiles_select_public ON public.profiles FOR SELECT USING (TRUE);

DROP POLICY IF EXISTS profiles_update_own_or_admin ON public.profiles;
CREATE POLICY profiles_update_own_or_admin ON public.profiles
    FOR UPDATE USING (auth.uid() = id OR public.is_admin_user())
    WITH CHECK (auth.uid() = id OR public.is_admin_user());

DROP POLICY IF EXISTS seller_apps_select ON public.seller_applications;
CREATE POLICY seller_apps_select ON public.seller_applications
    FOR SELECT USING (auth.uid() = user_id OR public.is_admin_user());

DROP POLICY IF EXISTS seller_apps_insert ON public.seller_applications;
CREATE POLICY seller_apps_insert ON public.seller_applications
    FOR INSERT WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS seller_apps_update_admin ON public.seller_applications;
CREATE POLICY seller_apps_update_admin ON public.seller_applications
    FOR UPDATE USING (public.is_admin_user())
    WITH CHECK (public.is_admin_user());

DROP POLICY IF EXISTS posts_select_public ON public.posts;
CREATE POLICY posts_select_public ON public.posts
    FOR SELECT USING (
        (
            is_hidden = FALSE
            AND EXISTS (
                SELECT 1 FROM public.profiles p
                WHERE p.id = posts.author_id AND p.is_suspended = FALSE
            )
        )
        OR public.is_admin_user()
    );

DROP POLICY IF EXISTS posts_insert_authenticated ON public.posts;
CREATE POLICY posts_insert_authenticated ON public.posts
    FOR INSERT WITH CHECK (
        auth.uid() = author_id
        AND EXISTS (
            SELECT 1 FROM public.profiles p
            WHERE p.id = auth.uid() AND p.is_suspended = FALSE
        )
    );

DROP POLICY IF EXISTS posts_update_owner_or_admin ON public.posts;
CREATE POLICY posts_update_owner_or_admin ON public.posts
    FOR UPDATE USING (auth.uid() = author_id OR public.is_admin_user())
    WITH CHECK (auth.uid() = author_id OR public.is_admin_user());

DROP POLICY IF EXISTS posts_delete_owner_or_admin ON public.posts;
CREATE POLICY posts_delete_owner_or_admin ON public.posts
    FOR DELETE USING (auth.uid() = author_id OR public.is_admin_user());

DROP POLICY IF EXISTS follows_select_public ON public.follows;
CREATE POLICY follows_select_public ON public.follows FOR SELECT USING (TRUE);

DROP POLICY IF EXISTS follows_insert_own ON public.follows;
CREATE POLICY follows_insert_own ON public.follows FOR INSERT WITH CHECK (auth.uid() = follower_id);

DROP POLICY IF EXISTS follows_delete_own ON public.follows;
CREATE POLICY follows_delete_own ON public.follows FOR DELETE USING (auth.uid() = follower_id);

DROP POLICY IF EXISTS likes_select_public ON public.post_likes;
CREATE POLICY likes_select_public ON public.post_likes FOR SELECT USING (TRUE);

DROP POLICY IF EXISTS likes_insert_own ON public.post_likes;
CREATE POLICY likes_insert_own ON public.post_likes FOR INSERT WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS likes_delete_own ON public.post_likes;
CREATE POLICY likes_delete_own ON public.post_likes FOR DELETE USING (auth.uid() = user_id);

DROP POLICY IF EXISTS comments_select_public ON public.post_comments;
CREATE POLICY comments_select_public ON public.post_comments FOR SELECT USING (TRUE);

DROP POLICY IF EXISTS comments_insert_own ON public.post_comments;
CREATE POLICY comments_insert_own ON public.post_comments FOR INSERT WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS comments_delete_own_or_admin ON public.post_comments;
CREATE POLICY comments_delete_own_or_admin ON public.post_comments
    FOR DELETE USING (auth.uid() = user_id OR public.is_admin_user());

DROP POLICY IF EXISTS engagement_insert_any ON public.engagement_events;
CREATE POLICY engagement_insert_any ON public.engagement_events
    FOR INSERT WITH CHECK (user_id IS NULL OR auth.uid() = user_id);

DROP POLICY IF EXISTS engagement_select_admin_or_own ON public.engagement_events;
CREATE POLICY engagement_select_admin_or_own ON public.engagement_events
    FOR SELECT USING (auth.uid() = user_id OR public.is_admin_user());

DROP POLICY IF EXISTS notifications_select_own ON public.notifications;
CREATE POLICY notifications_select_own ON public.notifications
    FOR SELECT USING (auth.uid() = recipient_id);

DROP POLICY IF EXISTS notifications_update_own ON public.notifications;
CREATE POLICY notifications_update_own ON public.notifications
    FOR UPDATE USING (auth.uid() = recipient_id)
    WITH CHECK (auth.uid() = recipient_id);

DROP POLICY IF EXISTS reports_insert_auth ON public.moderation_reports;
CREATE POLICY reports_insert_auth ON public.moderation_reports
    FOR INSERT WITH CHECK (auth.uid() = reporter_id);

DROP POLICY IF EXISTS reports_select_admin ON public.moderation_reports;
CREATE POLICY reports_select_admin ON public.moderation_reports
    FOR SELECT USING (auth.uid() = reporter_id OR public.is_admin_user());

DROP POLICY IF EXISTS reports_update_admin ON public.moderation_reports;
CREATE POLICY reports_update_admin ON public.moderation_reports
    FOR UPDATE USING (public.is_admin_user());

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES
    ('media-posts', 'media-posts', TRUE, 52428800, ARRAY['image/jpeg', 'image/png', 'image/webp', 'video/mp4', 'video/quicktime']),
    ('avatars', 'avatars', TRUE, 5242880, ARRAY['image/jpeg', 'image/png', 'image/webp'])
ON CONFLICT (id) DO NOTHING;

DROP POLICY IF EXISTS storage_public_read_media ON storage.objects;
CREATE POLICY storage_public_read_media ON storage.objects
    FOR SELECT USING (bucket_id IN ('media-posts', 'avatars'));

DROP POLICY IF EXISTS storage_auth_upload_media ON storage.objects;
CREATE POLICY storage_auth_upload_media ON storage.objects
    FOR INSERT WITH CHECK (
        bucket_id IN ('media-posts', 'avatars')
        AND auth.role() = 'authenticated'
        AND (storage.foldername(name))[1] = auth.uid()::TEXT
    );

DROP POLICY IF EXISTS storage_owner_delete_media ON storage.objects;
CREATE POLICY storage_owner_delete_media ON storage.objects
    FOR DELETE USING (
        bucket_id IN ('media-posts', 'avatars')
        AND (
            (auth.role() = 'authenticated' AND (storage.foldername(name))[1] = auth.uid()::TEXT)
            OR public.is_admin_user()
        )
    );
