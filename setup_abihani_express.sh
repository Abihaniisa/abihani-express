#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

# ==============================================================================
# Abihani Express — Termux Automated Build & Deployment Script (v1.0)
# Target Project Directory: ~/AbihaniExpress
# Remote Repository: https://github.com/Abihaniisa/abihani-express
# Founder / Initial Admin: abihaniexpress@gmail.com
# ==============================================================================

PROJECT_DIR="${HOME}/AbihaniExpress"
CREDS_DIR="${PROJECT_DIR}/Credentials"
ASSETS_DIR="${PROJECT_DIR}/Assets"
REMOTE_REPO="https://github.com/Abihaniisa/abihani-express.git"
FOUNDER_EMAIL="abihaniexpress@gmail.com"
PACKAGE_NAME="com.abihani.express"

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

log_info()  { echo -e "${BLUE}[INFO]${NC} $1"; }
log_ok()    { echo -e "${GREEN}[OK]${NC} $1"; }
log_warn()  { echo -e "${YELLOW}[ACTION NEEDED]${NC} $1"; }
log_err()   { echo -e "${RED}[ERROR]${NC} $1"; }

log_info "Checking project root at ${PROJECT_DIR}..."
mkdir -p "${PROJECT_DIR}" "${CREDS_DIR}" "${ASSETS_DIR}"
cd "${PROJECT_DIR}"

if [ ! -f "${ASSETS_DIR}/logo.png" ]; then
    log_warn "Assets/logo.png not found in ${ASSETS_DIR}. Place your logo at ${ASSETS_DIR}/logo.png before building."
fi

log_info "Inspecting Credentials directory..."
ls -la "${CREDS_DIR}" || true

SUPABASE_URL=""
SUPABASE_ANON_KEY=""
SUPABASE_SERVICE_ROLE_KEY=""
SUPABASE_PROJECT_REF=""
SUPABASE_DB_URL=""
RESEND_API_KEY=""
RESEND_SMTP_HOST="smtp.resend.com"
RESEND_SMTP_PORT="465"
RESEND_FROM_EMAIL="${FOUNDER_EMAIL}"
FCM_PROJECT_ID=""
FCM_SERVER_KEY=""

load_credentials_from_dir() {
    if [ ! -d "${CREDS_DIR}" ]; then
        return
    fi

    while IFS= read -r -d '' file; do
        case "$file" in
            *.env|*.txt|*.conf|*.properties)
                while IFS='=' read -r raw_key raw_val; do
                    key=$(echo "$raw_key" | tr -d '[:space:]' | tr '[:lower:]' '[:upper:]')
                    val=$(echo "$raw_val" | sed -e 's/^[[:space:]]*["'\'']//' -e 's/["'\''][[:space:]]*$//' -e 's/\r$//')
                    [ -z "$key" ] && continue
                    case "$key" in
                        SUPABASE_URL|NEXT_PUBLIC_SUPABASE_URL) [ -z "$SUPABASE_URL" ] && SUPABASE_URL="$val" ;;
                        SUPABASE_ANON_KEY|SUPABASE_KEY|NEXT_PUBLIC_SUPABASE_ANON_KEY) [ -z "$SUPABASE_ANON_KEY" ] && SUPABASE_ANON_KEY="$val" ;;
                        SUPABASE_SERVICE_ROLE_KEY|SUPABASE_SERVICE_KEY) [ -z "$SUPABASE_SERVICE_ROLE_KEY" ] && SUPABASE_SERVICE_ROLE_KEY="$val" ;;
                        SUPABASE_PROJECT_REF|PROJECT_REF) [ -z "$SUPABASE_PROJECT_REF" ] && SUPABASE_PROJECT_REF="$val" ;;
                        SUPABASE_DB_URL|DATABASE_URL) [ -z "$SUPABASE_DB_URL" ] && SUPABASE_DB_URL="$val" ;;
                        RESEND_API_KEY|RESEND_KEY|SMTP_PASS|SMTP_PASSWORD) [ -z "$RESEND_API_KEY" ] && RESEND_API_KEY="$val" ;;
                        RESEND_SMTP_HOST|SMTP_HOST) [ -n "$val" ] && RESEND_SMTP_HOST="$val" ;;
                        RESEND_SMTP_PORT|SMTP_PORT) [ -n "$val" ] && RESEND_SMTP_PORT="$val" ;;
                        RESEND_FROM_EMAIL|SMTP_USER|FROM_EMAIL) [ -n "$val" ] && RESEND_FROM_EMAIL="$val" ;;
                        FCM_PROJECT_ID|FIREBASE_PROJECT_ID|PROJECT_ID) [ -z "$FCM_PROJECT_ID" ] && FCM_PROJECT_ID="$val" ;;
                        FCM_SERVER_KEY|FIREBASE_SERVER_KEY) [ -z "$FCM_SERVER_KEY" ] && FCM_SERVER_KEY="$val" ;;
                    esac
                done < "$file"
                ;;
            *.json)
                if command -v python3 >/dev/null 2>&1; then
                    eval "$(python3 - "$file" << 'PYEOF'
import json, sys, shlex
try:
    with open(sys.argv[1], 'r', encoding='utf-8') as f:
        data = json.load(f)
    if isinstance(data, dict):
        mapping = {
            "project_id": "FCM_PROJECT_ID",
            "firebase_project_id": "FCM_PROJECT_ID",
            "supabase_url": "SUPABASE_URL",
            "supabase_anon_key": "SUPABASE_ANON_KEY",
            "supabase_service_role_key": "SUPABASE_SERVICE_ROLE_KEY",
            "supabase_project_ref": "SUPABASE_PROJECT_REF",
            "resend_api_key": "RESEND_API_KEY",
            "fcm_server_key": "FCM_SERVER_KEY",
        }
        for k, v in data.items():
            lk = str(k).lower()
            if lk in mapping and v:
                print(f"{mapping[lk]}={shlex.quote(str(v))}")
except Exception:
    pass
PYEOF
)" || true
                fi
                ;;
        esac
    done < <(find "${CREDS_DIR}" -maxdepth 3 -type f -print0)

    if [ -z "$SUPABASE_PROJECT_REF" ] && [ -n "$SUPABASE_URL" ]; then
        SUPABASE_PROJECT_REF=$(echo "$SUPABASE_URL" | sed -E 's#https?://([a-z0-9-]+)\.supabase\.co.*#\1#')
    fi
}

load_credentials_from_dir

GOOGLE_SERVICES_SRC=$(find "${CREDS_DIR}" -maxdepth 3 -name "google-services.json" | head -n 1 || true)

log_info "Updating Termux packages and checking required build tools..."
pkg update -y && pkg upgrade -y
pkg install -y git curl jq python openjdk-17 unzip zip wget supabase postgresql-client || true

ANDROID_HOME="${ANDROID_HOME:-${HOME}/android-sdk}"
export ANDROID_HOME
export PATH="${PATH}:${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools:${ANDROID_HOME}/build-tools/34.0.0"

if [ ! -d "${ANDROID_HOME}/platform-tools" ]; then
    log_warn "Android SDK not found at ${ANDROID_HOME}."
    log_info "If you have android-commandline-tools or an existing SDK on device storage, set ANDROID_HOME and re-run."
fi

log_info "Creating project directory structure..."
mkdir -p \
    "${PROJECT_DIR}/supabase/migrations" \
    "${PROJECT_DIR}/supabase/functions/send-notification" \
    "${PROJECT_DIR}/supabase/functions/review-seller-application" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/core/config" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/core/model" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/core/network" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/core/ranking" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/core/ui" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/feed" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/discover" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/create" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/activity" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/profile" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/auth" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/admin" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/whatsapp" \
    "${PROJECT_DIR}/app/src/main/java/com/abihani/express/service" \
    "${PROJECT_DIR}/app/src/main/res/values" \
    "${PROJECT_DIR}/app/src/main/res/drawable" \
    "${PROJECT_DIR}/app/src/main/res/xml"

cat << 'EOF' > "${PROJECT_DIR}/.gitignore"
Credentials/
.env
.env.*
local.properties
*.keystore
*.jks
google-services.json
**/google-services.json

.gradle/
build/
app/build/
captures/
.externalNativeBuild/
.cxx/
*.apk
*.aab
*.ap_

.idea/
*.iml
.DS_Store
Thumbs.db
supabase/.temp/
EOF

if [ -f "${ASSETS_DIR}/logo.png" ]; then
    cp "${ASSETS_DIR}/logo.png" "${PROJECT_DIR}/app/src/main/res/drawable/ic_abihani_logo.png"
    log_ok "Copied logo.png to app/src/main/res/drawable/ic_abihani_logo.png"
fi

if [ -n "${GOOGLE_SERVICES_SRC}" ] && [ -f "${GOOGLE_SERVICES_SRC}" ]; then
    cp "${GOOGLE_SERVICES_SRC}" "${PROJECT_DIR}/app/google-services.json"
    log_ok "Copied google-services.json into app/"
else
    log_warn "No google-services.json found in Credentials/. Place google-services.json in Credentials/ and re-run to enable FCM native push registration."
fi

cat << EOF > "${PROJECT_DIR}/local.properties"
sdk.dir=${ANDROID_HOME}
SUPABASE_URL=${SUPABASE_URL:-https://YOUR-PROJECT-REF.supabase.co}
SUPABASE_ANON_KEY=${SUPABASE_ANON_KEY:-YOUR_SUPABASE_ANON_KEY}
FOUNDER_ADMIN_EMAIL=${FOUNDER_EMAIL}
EOF

log_info "Writing Supabase SQL migration..."
cat << 'EOF' > "${PROJECT_DIR}/supabase/migrations/20261129000001_abihani_express_schema.sql"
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
EOF

cat << 'EOF' > "${PROJECT_DIR}/supabase/functions/review-seller-application/index.ts"
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

Deno.serve(async (req) => {
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), {
      status: 405,
      headers: { "Content-Type": "application/json" },
    });
  }

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
    const authHeader = req.headers.get("Authorization") ?? "";

    const userClient = createClient(supabaseUrl, Deno.env.get("SUPABASE_ANON_KEY") ?? "", {
      global: { headers: { Authorization: authHeader } },
    });
    const adminClient = createClient(supabaseUrl, serviceKey);

    const { data: authData, error: authErr } = await userClient.auth.getUser();
    if (authErr || !authData.user) {
      return new Response(JSON.stringify({ error: "Unauthorized" }), { status: 401 });
    }

    const callerId = authData.user.id;
    const { data: callerProfile } = await adminClient
      .from("profiles")
      .select("email, is_admin, is_suspended")
      .eq("id", callerId)
      .single();

    const isAdmin =
      callerProfile &&
      !callerProfile.is_suspended &&
      (callerProfile.is_admin === true ||
        (callerProfile.email ?? "").toLowerCase() === "abihaniexpress@gmail.com");

    if (!isAdmin) {
      return new Response(JSON.stringify({ error: "Forbidden: Admin privileges required" }), {
        status: 403,
      });
    }

    const { application_id, decision, reviewer_notes } = await req.json();
    if (!application_id || !["approved", "rejected"].includes(decision)) {
      return new Response(JSON.stringify({ error: "Invalid application_id or decision" }), {
        status: 400,
      });
    }

    const { data: appRow, error: appErr } = await adminClient
      .from("seller_applications")
      .select("*")
      .eq("id", application_id)
      .single();

    if (appErr || !appRow) {
      return new Response(JSON.stringify({ error: "Seller application not found" }), {
        status: 404,
      });
    }

    const nowIso = new Date().toISOString();
    await adminClient
      .from("seller_applications")
      .update({
        status: decision,
        reviewer_notes: reviewer_notes ?? null,
        reviewed_by: callerId,
        reviewed_at: nowIso,
        updated_at: nowIso,
      })
      .eq("id", application_id);

    const approved = decision === "approved";
    await adminClient
      .from("profiles")
      .update({
        is_seller_approved: approved,
        whatsapp_number: approved ? appRow.whatsapp_number : undefined,
        updated_at: nowIso,
      })
      .eq("id", appRow.user_id);

    await adminClient.from("notifications").insert({
      recipient_id: appRow.user_id,
      actor_id: callerId,
      notif_type: "seller_application",
      title: approved ? "Seller Application Approved!" : "Seller Application Update",
      body: approved
        ? `Your seller account for "${appRow.business_name}" is approved. Official Buy on WhatsApp is now active.`
        : `Your seller application for "${appRow.business_name}" was not approved. ${reviewer_notes ?? ""}`.trim(),
      target_user_id: appRow.user_id,
    });

    return new Response(
      JSON.stringify({ ok: true, application_id, decision, user_id: appRow.user_id }),
      { status: 200, headers: { "Content-Type": "application/json" } },
    );
  } catch (err) {
    return new Response(JSON.stringify({ error: String(err) }), {
      status: 500,
      headers: { "Content-Type": "application/json" },
    });
  }
});
EOF

cat << 'EOF' > "${PROJECT_DIR}/supabase/functions/send-notification/index.ts"
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

Deno.serve(async (req) => {
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), { status: 405 });
  }

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
    const fcmServerKey = Deno.env.get("FCM_SERVER_KEY") ?? "";
    const resendApiKey = Deno.env.get("RESEND_API_KEY") ?? "";
    const fromEmail = Deno.env.get("RESEND_FROM_EMAIL") ?? "abihaniexpress@gmail.com";

    const adminClient = createClient(supabaseUrl, serviceKey);
    const { recipient_id, title, body, send_email } = await req.json();

    if (!recipient_id || !title || !body) {
      return new Response(JSON.stringify({ error: "Missing recipient_id, title, or body" }), {
        status: 400,
      });
    }

    const { data: profile } = await adminClient
      .from("profiles")
      .select("email, fcm_token")
      .eq("id", recipient_id)
      .single();

    let fcmDelivered = false;
    if (profile?.fcm_token && fcmServerKey) {
      const fcmRes = await fetch("https://fcm.googleapis.com/fcm/send", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `key=${fcmServerKey}`,
        },
        body: JSON.stringify({
          to: profile.fcm_token,
          notification: { title, body },
          data: { recipient_id, title, body },
        }),
      });
      fcmDelivered = fcmRes.ok;
    }

    let emailDelivered = false;
    if (send_email && profile?.email && resendApiKey) {
      const resendRes = await fetch("https://api.resend.com/emails", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${resendApiKey}`,
        },
        body: JSON.stringify({
          from: `Abihani Express <${fromEmail}>`,
          to: [profile.email],
          subject: title,
          html: `<div style="font-family:sans-serif;padding:16px;color:#111;">
            <h2 style="color:#C8102E;margin-top:0;">Abihani Express</h2>
            <p><strong>${title}</strong></p>
            <p>${body}</p>
          </div>`,
        }),
      });
      emailDelivered = resendRes.ok;
    }

    return new Response(
      JSON.stringify({ ok: true, fcmDelivered, emailDelivered }),
      { status: 200, headers: { "Content-Type": "application/json" } },
    );
  } catch (err) {
    return new Response(JSON.stringify({ error: String(err) }), { status: 500 });
  }
});
EOF

cat << 'EOF' > "${PROJECT_DIR}/settings.gradle.kts"
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "AbihaniExpress"
include(":app")
EOF

cat << 'EOF' > "${PROJECT_DIR}/build.gradle.kts"
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "1.9.24" apply false
    id("com.google.gms.google-services") version "4.4.2" apply false
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/build.gradle.kts"
import java.util.Properties

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
}

if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.abihani.express"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.abihani.express"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"

        val supUrl = localProps.getProperty("SUPABASE_URL") ?: "https://placeholder.supabase.co"
        val supAnonKey = localProps.getProperty("SUPABASE_ANON_KEY") ?: "placeholder_anon_key"
        val founderEmail = localProps.getProperty("FOUNDER_ADMIN_EMAIL") ?: "abihaniexpress@gmail.com"

        buildConfigField("String", "SUPABASE_URL", "\"$supUrl\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"$supAnonKey\"")
        buildConfigField("String", "FOUNDER_ADMIN_EMAIL", "\"$founderEmail\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation("androidx.navigation:navigation-compose:2.7.7")

    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    implementation("androidx.media3:media3-exoplayer:1.4.0")
    implementation("androidx.media3:media3-ui:1.4.0")

    implementation(platform("com.google.firebase:firebase-bom:33.2.0"))
    implementation("com.google.firebase:firebase-messaging-ktx")
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/proguard-rules.pro"
-keepattributes *Annotation*
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/res/values/strings.xml"
<resources>
    <string name="app_name">Abihani Express</string>
    <string name="default_notification_channel_id">abihani_notifications</string>
    <string name="default_notification_channel_name">Abihani Express Updates</string>
</resources>
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/res/xml/network_security_config.xml"
<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
    <base-config cleartextTrafficPermitted="false" />
</network-security-config>
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/AndroidManifest.xml"
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
    <uses-permission android:name="android.permission.READ_MEDIA_VIDEO" />
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

    <queries>
        <package android:name="com.whatsapp" />
        <package android:name="com.whatsapp.w4b" />
    </queries>

    <application
        android:name=".AbihaniApplication"
        android:allowBackup="true"
        android:icon="@drawable/ic_abihani_logo"
        android:label="@string/app_name"
        android:networkSecurityConfig="@xml/network_security_config"
        android:roundIcon="@drawable/ic_abihani_logo"
        android:supportsRtl="true"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
            <intent-filter android:autoVerify="true">
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data
                    android:scheme="https"
                    android:host="abihani.express"
                    android:pathPrefix="/p/" />
            </intent-filter>
        </activity>

        <service
            android:name=".service.AbihaniFirebaseMessagingService"
            android:exported="false">
            <intent-filter>
                <action android:name="com.google.firebase.MESSAGING_EVENT" />
            </intent-filter>
        </service>
    </application>
</manifest>
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/core/config/AppConfig.kt"
package com.abihani.express.core.config

import com.abihani.express.BuildConfig

object AppConfig {
    const val SUPABASE_URL: String = BuildConfig.SUPABASE_URL
    const val SUPABASE_ANON_KEY: String = BuildConfig.SUPABASE_ANON_KEY
    const val FOUNDER_ADMIN_EMAIL: String = BuildConfig.FOUNDER_ADMIN_EMAIL
    const val SHARE_BASE_URL: String = "https://abihani.express/p"

    const val MAX_PHOTOS_PER_POST: Int = 5
    const val MAX_VIDEOS_PER_POST: Int = 1

    const val BUCKET_MEDIA_POSTS: String = "media-posts"
    const val BUCKET_AVATARS: String = "avatars"

    object RankingWeights {
        const val WATCH_TIME_WEIGHT: Double = 0.25
        const val COMPLETION_RATE_WEIGHT: Double = 0.25
        const val LIKES_WEIGHT: Double = 0.18
        const val COMMENTS_WEIGHT: Double = 0.15
        const val SHARES_WEIGHT: Double = 0.12
        const val RECENCY_HALF_LIFE_HOURS: Double = 24.0
        const val RECENCY_WEIGHT: Double = 0.30
        const val NEW_POST_DISCOVERY_BOOST: Double = 0.22
        const val NEW_POST_MAX_AGE_HOURS: Double = 18.0
        const val FOLLOWED_SELLER_BOOST: Double = 0.35
        const val SAME_SELLER_PENALTY_STEP: Double = 0.28
    }

    fun isFounderAdmin(email: String?, isAdminFlag: Boolean = false): Boolean {
        if (isAdminFlag) return true
        return !email.isNullOrBlank() && email.trim().equals(FOUNDER_ADMIN_EMAIL, ignoreCase = true)
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/core/model/Models.kt"
package com.abihani.express.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    val id: String = "",
    val email: String = "",
    @SerialName("full_name") val fullName: String = "",
    val username: String? = null,
    val bio: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("profile_location") val profileLocation: String = "",
    @SerialName("whatsapp_number") val whatsappNumber: String = "",
    @SerialName("is_seller_approved") val isSellerApproved: Boolean = false,
    @SerialName("is_admin") val isAdmin: Boolean = false,
    @SerialName("is_suspended") val isSuspended: Boolean = false,
    @SerialName("followers_count") val followersCount: Int = 0,
    @SerialName("following_count") val followingCount: Int = 0
) {
    fun displayName(): String =
        fullName.ifBlank { username ?: email.substringBefore("@").ifBlank { "Member" } }
}

@Serializable
data class SellerApplication(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("business_name") val businessName: String = "",
    @SerialName("whatsapp_number") val whatsappNumber: String = "",
    @SerialName("product_location") val productLocation: String = "",
    @SerialName("category_focus") val categoryFocus: String = "General",
    @SerialName("pitch_notes") val pitchNotes: String = "",
    val status: String = "pending",
    @SerialName("reviewer_notes") val reviewerNotes: String? = null,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class ProductPost(
    val id: String = "",
    @SerialName("author_id") val authorId: String = "",
    @SerialName("media_type") val mediaType: String = "photo",
    @SerialName("media_urls") val mediaUrls: List<String> = emptyList(),
    @SerialName("video_duration_sec") val videoDurationSec: Int? = null,
    @SerialName("product_name") val productName: String = "",
    val description: String = "",
    @SerialName("price_amount") val priceAmount: Double = 0.0,
    @SerialName("currency_code") val currencyCode: String = "NGN",
    @SerialName("product_location") val productLocation: String = "",
    val category: String = "General",
    @SerialName("share_slug") val shareSlug: String = "",
    @SerialName("likes_count") val likesCount: Int = 0,
    @SerialName("comments_count") val commentsCount: Int = 0,
    @SerialName("shares_count") val sharesCount: Int = 0,
    @SerialName("views_count") val viewsCount: Int = 0,
    @SerialName("avg_watch_ms") val avgWatchMs: Long = 0L,
    @SerialName("completion_rate") val completionRate: Float = 0f,
    @SerialName("is_hidden") val isHidden: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    val sellerName: String = "",
    val sellerUsername: String = "",
    val sellerAvatarUrl: String? = null,
    val sellerProfileLocation: String = "",
    val sellerWhatsappNumber: String = "",
    val sellerApproved: Boolean = false,
    val sellerFollowersCount: Int = 0,
    val isLikedByMe: Boolean = false,
    val isFollowedByMe: Boolean = false
)

@Serializable
data class PostComment(
    val id: String = "",
    @SerialName("post_id") val postId: String = "",
    @SerialName("user_id") val userId: String = "",
    val content: String = "",
    @SerialName("created_at") val createdAt: String = "",
    val authorName: String = "",
    val authorUsername: String = ""
)

@Serializable
data class NotificationItem(
    val id: String = "",
    @SerialName("recipient_id") val recipientId: String = "",
    @SerialName("actor_id") val actorId: String? = null,
    @SerialName("notif_type") val notifType: String = "system",
    val title: String = "",
    val body: String = "",
    @SerialName("target_post_id") val targetPostId: String? = null,
    @SerialName("target_user_id") val targetUserId: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String = ""
)
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/core/ranking/FeedRankingEngine.kt"
package com.abihani.express.core.ranking

import com.abihani.express.core.config.AppConfig
import com.abihani.express.core.model.ProductPost
import java.time.Duration
import java.time.Instant
import kotlin.math.ln
import kotlin.math.pow

object FeedRankingEngine {

    fun rankForYou(
        posts: List<ProductPost>,
        followedSellerIds: Set<String>,
        nowInstant: Instant = Instant.now()
    ): List<ProductPost> {
        val w = AppConfig.RankingWeights
        val scored = posts.map { post ->
            val ageHours = parseAgeHours(post.createdAt, nowInstant).coerceAtLeast(0.0)
            val watchSeconds = (post.avgWatchMs / 1000.0).coerceAtLeast(0.0)

            val watchScore = ln(1.0 + watchSeconds) * w.WATCH_TIME_WEIGHT
            val completionScore = post.completionRate.coerceIn(0f, 1f) * w.COMPLETION_RATE_WEIGHT
            val likesScore = ln(1.0 + post.likesCount.coerceAtLeast(0)) * w.LIKES_WEIGHT
            val commentsScore = ln(1.0 + post.commentsCount.coerceAtLeast(0)) * w.COMMENTS_WEIGHT
            val sharesScore = ln(1.0 + post.sharesCount.coerceAtLeast(0)) * w.SHARES_WEIGHT

            val recencyDecay = 0.5.pow(ageHours / w.RECENCY_HALF_LIFE_HOURS) * w.RECENCY_WEIGHT
            val discoveryBoost = if (ageHours <= w.NEW_POST_MAX_AGE_HOURS && post.viewsCount < 25) {
                w.NEW_POST_DISCOVERY_BOOST
            } else {
                0.0
            }
            val followedBoost = if (followedSellerIds.contains(post.authorId) || post.isFollowedByMe) {
                w.FOLLOWED_SELLER_BOOST
            } else {
                0.0
            }

            val baseScore = watchScore + completionScore + likesScore + commentsScore +
                sharesScore + recencyDecay + discoveryBoost + followedBoost
            post to baseScore
        }.sortedByDescending { it.second }.map { it.first }

        val remaining = scored.toMutableList()
        val ordered = mutableListOf<ProductPost>()
        val recentAuthors = ArrayDeque<String>()

        while (remaining.isNotEmpty()) {
            var bestIndex = 0
            var bestAdjustedScore = Double.NEGATIVE_INFINITY

            for (i in remaining.indices) {
                val candidate = remaining[i]
                val repeatCount = recentAuthors.count { it == candidate.authorId }
                val penalty = repeatCount * w.SAME_SELLER_PENALTY_STEP
                val rawIndexBonus = (remaining.size - i) * 0.01
                val adjusted = rawIndexBonus - penalty

                if (adjusted > bestAdjustedScore) {
                    bestAdjustedScore = adjusted
                    bestIndex = i
                }
            }

            val chosen = remaining.removeAt(bestIndex)
            ordered.add(chosen)
            recentAuthors.addLast(chosen.authorId)
            if (recentAuthors.size > 3) {
                recentAuthors.removeFirst()
            }
        }

        return ordered
    }

    fun rankFollowing(
        posts: List<ProductPost>,
        followedSellerIds: Set<String>
    ): List<ProductPost> {
        return posts
            .filter { followedSellerIds.contains(it.authorId) || it.isFollowedByMe }
            .sortedByDescending { it.createdAt }
    }

    private fun parseAgeHours(isoTimestamp: String, now: Instant): Double {
        return try {
            val parsed = Instant.parse(isoTimestamp)
            Duration.between(parsed, now).toMinutes() / 60.0
        } catch (_: Exception) {
            12.0
        }
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/core/network/SupabaseApiClient.kt"
package com.abihani.express.core.network

import android.content.Context
import android.content.SharedPreferences
import com.abihani.express.core.config.AppConfig
import com.abihani.express.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

@Serializable
data class AuthSession(
    val accessToken: String = "",
    val refreshToken: String = "",
    val userId: String = "",
    val email: String = ""
)

class SupabaseApiClient(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("abihani_session_prefs", Context.MODE_PRIVATE)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun getSession(): AuthSession? {
        val raw = prefs.getString("session_json", null) ?: return null
        return runCatching { json.decodeFromString<AuthSession>(raw) }.getOrNull()
    }

    fun saveSession(session: AuthSession?) {
        if (session == null || session.accessToken.isBlank()) {
            prefs.edit().remove("session_json").apply()
        } else {
            prefs.edit().putString("session_json", json.encodeToString(session)).apply()
        }
    }

    private fun authBearer(): String {
        val token = getSession()?.accessToken
        return if (!token.isNullOrBlank()) "Bearer $token" else "Bearer ${AppConfig.SUPABASE_ANON_KEY}"
    }

    private fun baseHeaders(builder: Request.Builder) {
        builder.header("apikey", AppConfig.SUPABASE_ANON_KEY)
        builder.header("Authorization", authBearer())
    }

    suspend fun signUpWithEmail(email: String, password: String, fullName: String): Result<AuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("email", email.trim())
                    put("password", password)
                    put("data", buildJsonObject {
                        put("full_name", fullName.trim())
                    })
                }
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/auth/v1/signup")
                    .header("apikey", AppConfig.SUPABASE_ANON_KEY)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Sign up failed"))
                    val obj = json.parseToJsonElement(bodyStr).jsonObject
                    val userObj = obj["user"]?.jsonObject
                    val session = AuthSession(
                        accessToken = obj["access_token"]?.jsonPrimitive?.content ?: "",
                        refreshToken = obj["refresh_token"]?.jsonPrimitive?.content ?: "",
                        userId = userObj?.get("id")?.jsonPrimitive?.content ?: "",
                        email = userObj?.get("email")?.jsonPrimitive?.content ?: email.trim()
                    )
                    if (session.accessToken.isNotBlank()) saveSession(session)
                    session
                }
            }
        }

    suspend fun signInWithEmail(email: String, password: String): Result<AuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("email", email.trim())
                    put("password", password)
                }
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/auth/v1/token?grant_type=password")
                    .header("apikey", AppConfig.SUPABASE_ANON_KEY)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Invalid email or password"))
                    val obj = json.parseToJsonElement(bodyStr).jsonObject
                    val userObj = obj["user"]?.jsonObject
                    val session = AuthSession(
                        accessToken = obj["access_token"]?.jsonPrimitive?.content ?: error("Missing access token"),
                        refreshToken = obj["refresh_token"]?.jsonPrimitive?.content ?: "",
                        userId = userObj?.get("id")?.jsonPrimitive?.content ?: "",
                        email = userObj?.get("email")?.jsonPrimitive?.content ?: email.trim()
                    )
                    saveSession(session)
                    session
                }
            }
        }

    suspend fun requestPasswordReset(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject { put("email", email.trim()) }
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/auth/v1/recover")
                .header("apikey", AppConfig.SUPABASE_ANON_KEY)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Password recovery request failed"))
            }
        }
    }

    fun signOut() {
        saveSession(null)
    }

    suspend fun getProfile(userId: String): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?id=eq.$userId&select=*")
                .also { baseHeaders(it) }
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Could not load profile"))
                json.decodeFromString<List<UserProfile>>(bodyStr).firstOrNull() ?: error("Profile not found")
            }
        }
    }

    suspend fun updateProfile(profile: UserProfile): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("full_name", profile.fullName)
                put("username", profile.username ?: "")
                put("bio", profile.bio)
                put("profile_location", profile.profileLocation)
                put("whatsapp_number", profile.whatsappNumber)
                profile.avatarUrl?.let { put("avatar_url", it) }
            }
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?id=eq.${profile.id}")
                .also { baseHeaders(it) }
                .header("Prefer", "return=representation")
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to update profile"))
                json.decodeFromString<List<UserProfile>>(bodyStr).firstOrNull() ?: profile
            }
        }
    }

    suspend fun updateFcmToken(userId: String, token: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject { put("fcm_token", token) }
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?id=eq.$userId")
                .also { baseHeaders(it) }
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Failed to register push token")
            }
        }
    }

    suspend fun getFollowedSellerIds(followerId: String): Set<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/follows?follower_id=eq.$followerId&select=following_id")
                .also { baseHeaders(it) }
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext emptySet()
                val arr = json.parseToJsonElement(bodyStr).jsonArray
                arr.mapNotNull { it.jsonObject["following_id"]?.jsonPrimitive?.content }.toSet()
            }
        }.getOrDefault(emptySet())
    }

    suspend fun toggleFollow(followerId: String, targetSellerId: String, currentlyFollowing: Boolean): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (currentlyFollowing) {
                    val req = Request.Builder()
                        .url("${AppConfig.SUPABASE_URL}/rest/v1/follows?follower_id=eq.$followerId&following_id=eq.$targetSellerId")
                        .also { baseHeaders(it) }
                        .delete()
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Unfollow failed"))
                    }
                    false
                } else {
                    val payload = buildJsonObject {
                        put("follower_id", followerId)
                        put("following_id", targetSellerId)
                    }
                    val req = Request.Builder()
                        .url("${AppConfig.SUPABASE_URL}/rest/v1/follows")
                        .also { baseHeaders(it) }
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Follow failed"))
                    }
                    true
                }
            }
        }

    suspend fun fetchPostsWithSellers(currentUserId: String? = null): Result<List<ProductPost>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val postsReq = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/posts?is_hidden=eq.false&order=created_at.desc&limit=100")
                    .also { baseHeaders(it) }
                    .get()
                    .build()

                val profilesReq = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?select=id,full_name,username,avatar_url,profile_location,whatsapp_number,is_seller_approved,followers_count")
                    .also { baseHeaders(it) }
                    .get()
                    .build()

                val likedPostIds = mutableSetOf<String>()
                if (!currentUserId.isNullOrBlank()) {
                    val likesReq = Request.Builder()
                        .url("${AppConfig.SUPABASE_URL}/rest/v1/post_likes?user_id=eq.$currentUserId&select=post_id")
                        .also { baseHeaders(it) }
                        .get()
                        .build()
                    client.newCall(likesReq).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                            arr.mapNotNullTo(likedPostIds) { it.jsonObject["post_id"]?.jsonPrimitive?.content }
                        }
                    }
                }

                val followedIds = if (!currentUserId.isNullOrBlank()) getFollowedSellerIds(currentUserId) else emptySet()

                val profilesMap = mutableMapOf<String, UserProfile>()
                client.newCall(profilesReq).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to load sellers"))
                    json.decodeFromString<List<UserProfile>>(bodyStr).forEach { profilesMap[it.id] = it }
                }

                client.newCall(postsReq).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to load marketplace feed"))
                    val rawPosts = json.decodeFromString<List<ProductPost>>(bodyStr)
                    rawPosts.map { post ->
                        val seller = profilesMap[post.authorId]
                        post.copy(
                            sellerName = seller?.displayName() ?: "Seller",
                            sellerUsername = seller?.username ?: "seller",
                            sellerAvatarUrl = seller?.avatarUrl,
                            sellerProfileLocation = seller?.profileLocation ?: "",
                            sellerWhatsappNumber = seller?.whatsappNumber ?: "",
                            sellerApproved = seller?.isSellerApproved ?: false,
                            sellerFollowersCount = seller?.followersCount ?: 0,
                            isLikedByMe = likedPostIds.contains(post.id),
                            isFollowedByMe = followedIds.contains(post.authorId)
                        )
                    }
                }
            }
        }

    suspend fun createPost(
        authorId: String,
        mediaType: String,
        mediaUrls: List<String>,
        productName: String,
        description: String,
        priceAmount: Double,
        currencyCode: String,
        productLocation: String,
        category: String,
        videoDurationSec: Int? = null
    ): Result<ProductPost> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("author_id", authorId)
                put("media_type", mediaType)
                put("media_urls", json.encodeToString(mediaUrls).let { json.parseToJsonElement(it) })
                videoDurationSec?.let { put("video_duration_sec", it) }
                put("product_name", productName.trim())
                put("description", description.trim())
                put("price_amount", priceAmount)
                put("currency_code", currencyCode.trim().uppercase())
                put("product_location", productLocation.trim())
                put("category", category.trim().ifBlank { "General" })
            }
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/posts")
                .also { baseHeaders(it) }
                .header("Prefer", "return=representation")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to publish listing"))
                json.decodeFromString<List<ProductPost>>(bodyStr).first()
            }
        }
    }

    suspend fun toggleLike(userId: String, postId: String, currentlyLiked: Boolean): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (currentlyLiked) {
                    val req = Request.Builder()
                        .url("${AppConfig.SUPABASE_URL}/rest/v1/post_likes?user_id=eq.$userId&post_id=eq.$postId")
                        .also { baseHeaders(it) }
                        .delete()
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Unlike failed"))
                    }
                    false
                } else {
                    val payload = buildJsonObject {
                        put("user_id", userId)
                        put("post_id", postId)
                    }
                    val req = Request.Builder()
                        .url("${AppConfig.SUPABASE_URL}/rest/v1/post_likes")
                        .also { baseHeaders(it) }
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Like failed"))
                    }
                    true
                }
            }
        }

    suspend fun fetchComments(postId: String): Result<List<PostComment>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/post_comments?post_id=eq.$postId&order=created_at.asc")
                .also { baseHeaders(it) }
                .get()
                .build()

            val profilesReq = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?select=id,full_name,username")
                .also { baseHeaders(it) }
                .get()
                .build()

            val names = mutableMapOf<String, Pair<String, String>>()
            client.newCall(profilesReq).execute().use { pResp ->
                if (pResp.isSuccessful) {
                    json.decodeFromString<List<UserProfile>>(pResp.body?.string().orEmpty()).forEach {
                        names[it.id] = it.displayName() to (it.username ?: "member")
                    }
                }
            }

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to load comments"))
                json.decodeFromString<List<PostComment>>(bodyStr).map { c ->
                    val info = names[c.userId]
                    c.copy(authorName = info?.first ?: "Member", authorUsername = info?.second ?: "member")
                }
            }
        }
    }

    suspend fun addComment(postId: String, userId: String, content: String): Result<PostComment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("post_id", postId)
                    put("user_id", userId)
                    put("content", content.trim())
                }
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/post_comments")
                    .also { baseHeaders(it) }
                    .header("Prefer", "return=representation")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to post comment"))
                    json.decodeFromString<List<PostComment>>(bodyStr).first()
                }
            }
        }

    suspend fun recordEngagementEvent(
        postId: String,
        userId: String?,
        eventType: String,
        watchDurationMs: Long = 0L,
        completedVideo: Boolean = false
    ) {
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("post_id", postId)
                    if (!userId.isNullOrBlank()) put("user_id", userId)
                    put("event_type", eventType)
                    put("watch_duration_ms", watchDurationMs.coerceAtLeast(0L))
                    put("completed_video", completedVideo)
                }
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/engagement_events")
                    .also { baseHeaders(it) }
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().close()
            }
        }
    }

    suspend fun uploadFileToBucket(
        bucket: String,
        objectPath: String,
        bytes: ByteArray,
        mimeType: String,
        onProgress: (Float) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(0.25f)
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/storage/v1/object/$bucket/$objectPath")
                .also { baseHeaders(it) }
                .header("Content-Type", mimeType)
                .header("x-upsert", "true")
                .post(bytes.toRequestBody(mimeType.toMediaType()))
                .build()

            onProgress(0.65f)
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Upload failed"))
                onProgress(1.0f)
                "${AppConfig.SUPABASE_URL}/storage/v1/object/public/$bucket/$objectPath"
            }
        }
    }

    suspend fun fetchNotifications(recipientId: String): Result<List<NotificationItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/notifications?recipient_id=eq.$recipientId&order=created_at.desc&limit=50")
                    .also { baseHeaders(it) }
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to load notifications"))
                    json.decodeFromString<List<NotificationItem>>(bodyStr)
                }
            }
        }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject { put("is_read", true) }
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/notifications?id=eq.$notificationId")
                .also { baseHeaders(it) }
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Failed to update notification")
            }
        }
    }

    suspend fun submitSellerApplication(app: SellerApplication): Result<SellerApplication> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("user_id", app.userId)
                    put("business_name", app.businessName.trim())
                    put("whatsapp_number", app.whatsappNumber.trim())
                    put("product_location", app.productLocation.trim())
                    put("category_focus", app.categoryFocus.trim())
                    put("pitch_notes", app.pitchNotes.trim())
                }
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/seller_applications?on_conflict=user_id")
                    .also { baseHeaders(it) }
                    .header("Prefer", "resolution=merge-duplicates,return=representation")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to submit seller application"))
                    json.decodeFromString<List<SellerApplication>>(bodyStr).first()
                }
            }
        }

    suspend fun getMySellerApplication(userId: String): Result<SellerApplication?> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/seller_applications?user_id=eq.$userId&select=*")
                .also { baseHeaders(it) }
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to check seller status"))
                json.decodeFromString<List<SellerApplication>>(bodyStr).firstOrNull()
            }
        }
    }

    suspend fun adminFetchSellerApplications(): Result<List<SellerApplication>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/seller_applications?order=created_at.desc")
                .also { baseHeaders(it) }
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to load seller applications"))
                json.decodeFromString<List<SellerApplication>>(bodyStr)
            }
        }
    }

    suspend fun adminReviewSellerApplication(
        applicationId: String,
        targetUserId: String,
        whatsappNumber: String,
        decision: String,
        reviewerNotes: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val fnPayload = buildJsonObject {
                put("application_id", applicationId)
                put("decision", decision)
                put("reviewer_notes", reviewerNotes)
            }
            val fnReq = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/functions/v1/review-seller-application")
                .also { baseHeaders(it) }
                .post(fnPayload.toString().toRequestBody(jsonMediaType))
                .build()

            val fnOk = client.newCall(fnReq).execute().use { it.isSuccessful }
            if (!fnOk) {
                val appUpdate = buildJsonObject {
                    put("status", decision)
                    put("reviewer_notes", reviewerNotes)
                }
                val patchApp = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/seller_applications?id=eq.$applicationId")
                    .also { baseHeaders(it) }
                    .patch(appUpdate.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(patchApp).execute().use { resp ->
                    if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Review update failed"))
                }

                val profUpdate = buildJsonObject {
                    put("is_seller_approved", decision == "approved")
                    if (decision == "approved" && whatsappNumber.isNotBlank()) {
                        put("whatsapp_number", whatsappNumber)
                    }
                }
                val patchProf = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?id=eq.$targetUserId")
                    .also { baseHeaders(it) }
                    .patch(profUpdate.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(patchProf).execute().use { resp ->
                    if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Seller approval update failed"))
                }
            }
        }
    }

    suspend fun adminModeratePost(postId: String, hidePost: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject { put("is_hidden", hidePost) }
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/posts?id=eq.$postId")
                .also { baseHeaders(it) }
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Moderation update failed"))
            }
        }
    }

    suspend fun adminModerateUserSuspension(userId: String, suspendUser: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject { put("is_suspended", suspendUser) }
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?id=eq.$userId")
                    .also { baseHeaders(it) }
                    .patch(payload.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "User moderation failed"))
                }
            }
        }

    private fun parseErrorMessage(raw: String, fallback: String): String {
        return runCatching {
            val obj = json.parseToJsonElement(raw) as? JsonObject
            obj?.get("msg")?.jsonPrimitive?.content
                ?: obj?.get("message")?.jsonPrimitive?.content
                ?: obj?.get("error_description")?.jsonPrimitive?.content
                ?: fallback
        }.getOrDefault(fallback)
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/core/ui/Theme.kt"
package com.abihani.express.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AbihaniRed = Color(0xFFC8102E)
val AbihaniRedDark = Color(0xFF960A20)
val AbihaniBlack = Color(0xFF0D0E12)
val AbihaniCharcoal = Color(0xFF181A20)
val AbihaniSurfaceNeutral = Color(0xFFF6F6F8)
val AbihaniCardNeutral = Color(0xFFFFFFFF)
val AbihaniBorderNeutral = Color(0xFFE2E4E9)
val AbihaniMutedText = Color(0xFF5F6472)

val AbihaniLightColors = lightColorScheme(
    primary = AbihaniRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5EA),
    onPrimaryContainer = AbihaniRedDark,
    secondary = AbihaniBlack,
    onSecondary = Color.White,
    background = AbihaniSurfaceNeutral,
    onBackground = AbihaniBlack,
    surface = AbihaniCardNeutral,
    onSurface = AbihaniBlack,
    surfaceVariant = Color(0xFFECEEF2),
    onSurfaceVariant = AbihaniMutedText,
    outline = AbihaniBorderNeutral
)

val AbihaniDarkColors = darkColorScheme(
    primary = AbihaniRed,
    onPrimary = Color.White,
    primaryContainer = AbihaniRedDark,
    onPrimaryContainer = Color.White,
    secondary = Color.White,
    onSecondary = AbihaniBlack,
    background = AbihaniBlack,
    onBackground = Color.White,
    surface = AbihaniCharcoal,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF252830),
    onSurfaceVariant = Color(0xFFB3B8C5),
    outline = Color(0xFF323642)
)

@Composable
fun AbihaniTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) AbihaniDarkColors else AbihaniLightColors,
        content = content
    )
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/whatsapp/WhatsAppHelper.kt"
package com.abihani.express.features.whatsapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.abihani.express.core.config.AppConfig
import com.abihani.express.core.model.ProductPost

object WhatsAppHelper {

    fun buildListingLink(post: ProductPost): String {
        val slug = post.shareSlug.ifBlank { post.id }
        return "${AppConfig.SHARE_BASE_URL}/$slug"
    }

    fun launchBuyOnWhatsApp(context: Context, post: ProductPost) {
        if (!post.sellerApproved) {
            Toast.makeText(
                context,
                "Official Buy on WhatsApp is only available for approved sellers.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val cleanDigits = post.sellerWhatsappNumber.filter { it.isDigit() }
        if (cleanDigits.isBlank()) {
            Toast.makeText(
                context,
                "Seller WhatsApp number is unavailable for this listing.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val listingLink = buildListingLink(post)
        val priceFormatted = "${post.currencyCode} ${String.format("%,.2f", post.priceAmount)}"
        val message = buildString {
            append("Hello ${post.sellerName}, I found your listing on Abihani Express:\n")
            append("• Product: ${post.productName}\n")
            append("• Price: $priceFormatted\n")
            append("• Location: ${post.productLocation}\n")
            append("• Link: $listingLink\n\n")
            append("Is this still available? Let's arrange payment and delivery.")
        }

        val encodedMsg = Uri.encode(message)
        val uri = Uri.parse("https://wa.me/$cleanDigits?text=$encodedMsg")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Unable to open WhatsApp on this device.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun shareListing(context: Context, post: ProductPost) {
        val link = buildListingLink(post)
        val shareText = "Check out \"${post.productName}\" (${post.currencyCode} ${post.priceAmount}) on Abihani Express: $link"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Share Listing"))
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/service/AbihaniFirebaseMessagingService.kt"
package com.abihani.express.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.abihani.express.AbihaniApplication
import com.abihani.express.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AbihaniFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val app = applicationContext as? AbihaniApplication ?: return
        val session = app.apiClient.getSession() ?: return
        if (session.userId.isNotBlank()) {
            CoroutineScope(Dispatchers.IO).launch {
                app.apiClient.updateFcmToken(session.userId, token)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title ?: message.data["title"] ?: "Abihani Express"
        val body = message.notification?.body ?: message.data["body"] ?: "You have a new marketplace update."
        showLocalNotification(title, body)
    }

    private fun showLocalNotification(title: String, body: String) {
        val channelId = getString(R.string.default_notification_channel_id)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                getString(R.string.default_notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            )
            manager.createNotificationChannel(channel)
        }

        val notif = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_abihani_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()

        manager.notify(System.currentTimeMillis().toInt(), notif)
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/feed/VideoPlayerSurface.kt"
package com.abihani.express.features.feed

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

@Composable
fun VideoPlayerSurface(
    videoUrl: String,
    isActive: Boolean,
    onVideoCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val exoPlayer = remember(videoUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(videoUrl)))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        onVideoCompleted()
                    }
                }
            })
        }
    }

    DisposableEffect(isActive, exoPlayer) {
        exoPlayer.playWhenReady = isActive
        onDispose {
            exoPlayer.playWhenReady = false
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                player = exoPlayer
                useController = false
            }
        },
        modifier = modifier.fillMaxSize()
    )
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/feed/MarketFeedScreen.kt"
package com.abihani.express.features.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abihani.express.core.model.ProductPost
import com.abihani.express.core.ui.AbihaniBlack
import com.abihani.express.core.ui.AbihaniRed
import com.abihani.express.features.whatsapp.WhatsAppHelper

@Composable
fun MarketFeedScreen(
    forYouPosts: List<ProductPost>,
    followingPosts: List<ProductPost>,
    isLoading: Boolean,
    errorMessage: String?,
    isAuthenticated: Boolean,
    onRefresh: () -> Unit,
    onRequireAuth: () -> Unit,
    onToggleLike: (ProductPost) -> Unit,
    onToggleFollow: (ProductPost) -> Unit,
    onOpenComments: (ProductPost) -> Unit,
    onOpenSellerProfile: (ProductPost) -> Unit,
    onTrackWatchTime: (ProductPost, Long, Boolean) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val activePosts = if (selectedTab == 0) forYouPosts else followingPosts

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AbihaniBlack)
    ) {
        when {
            isLoading && activePosts.isEmpty() -> {
                CircularProgressIndicator(
                    color = AbihaniRed,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            errorMessage != null && activePosts.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(errorMessage, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onRefresh,
                        colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed)
                    ) {
                        Text("Retry", color = Color.White)
                    }
                }
            }
            activePosts.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (selectedTab == 1) "Follow sellers to see their latest drops here."
                        else "No listings available right now.",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onRefresh) {
                        Text("Refresh Feed", color = Color.White)
                    }
                }
            }
            else -> {
                val pagerState = rememberPagerState(pageCount = { activePosts.size })

                VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { pageIndex ->
                    val post = activePosts[pageIndex]
                    val isCurrentPage = pagerState.currentPage == pageIndex

                    LaunchedEffect(post.id, isCurrentPage) {
                        if (isCurrentPage) {
                            val startMs = System.currentTimeMillis()
                            try {
                                kotlinx.coroutines.delay(15000)
                            } finally {
                                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(250L)
                                onTrackWatchTime(post, elapsed, false)
                            }
                        }
                    }

                    FeedPostSlide(
                        post = post,
                        isCurrentPage = isCurrentPage,
                        isAuthenticated = isAuthenticated,
                        onRequireAuth = onRequireAuth,
                        onToggleLike = { onToggleLike(post) },
                        onToggleFollow = { onToggleFollow(post) },
                        onOpenComments = { onOpenComments(post) },
                        onShare = { WhatsAppHelper.shareListing(context, post) },
                        onBuyWhatsApp = { WhatsAppHelper.launchBuyOnWhatsApp(context, post) },
                        onOpenSeller = { onOpenSellerProfile(post) },
                        onVideoCompleted = { onTrackWatchTime(post, (post.videoDurationSec ?: 10) * 1000L, true) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("For You", "Following").forEachIndexed { idx, label ->
                val selected = selectedTab == idx
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { selectedTab = idx }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(3.dp)
                            .background(if (selected) AbihaniRed else Color.Transparent, CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedPostSlide(
    post: ProductPost,
    isCurrentPage: Boolean,
    isAuthenticated: Boolean,
    onRequireAuth: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenComments: () -> Unit,
    onShare: () -> Unit,
    onBuyWhatsApp: () -> Unit,
    onOpenSeller: () -> Unit,
    onVideoCompleted: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (post.mediaType == "video" && post.mediaUrls.isNotEmpty()) {
            VideoPlayerSurface(
                videoUrl = post.mediaUrls.first(),
                isActive = isCurrentPage,
                onVideoCompleted = onVideoCompleted
            )
        } else {
            val photos = post.mediaUrls.take(5)
            if (photos.size > 1) {
                val photoPager = rememberPagerState(pageCount = { photos.size })
                HorizontalPager(state = photoPager, modifier = Modifier.fillMaxSize()) { idx ->
                    MediaPlaceholderSurface(
                        url = photos[idx],
                        label = "${post.productName} (${idx + 1}/${photos.size})"
                    )
                }
            } else {
                MediaPlaceholderSurface(
                    url = photos.firstOrNull().orEmpty(),
                    label = post.productName
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.48f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 108.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(AbihaniRed)
                    .clickable(onClick = onOpenSeller),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = post.sellerName.take(1).uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!post.isFollowedByMe) {
                Surface(
                    color = AbihaniRed,
                    shape = RoundedCornerShape(99.dp),
                    modifier = Modifier.clickable {
                        if (!isAuthenticated) onRequireAuth() else onToggleFollow()
                    }
                ) {
                    Text(
                        text = "Follow",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = { if (!isAuthenticated) onRequireAuth() else onToggleLike() }) {
                    Icon(
                        imageVector = if (post.isLikedByMe) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (post.isLikedByMe) AbihaniRed else Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text("${post.likesCount}", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onOpenComments) {
                    Icon(
                        imageVector = Icons.Filled.ChatBubbleOutline,
                        contentDescription = "Comments",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text("${post.commentsCount}", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text("${post.sharesCount}", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(start = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.clickable(onClick = onOpenSeller)
            ) {
                Text(
                    text = "@${post.sellerUsername}",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (post.sellerApproved) {
                    Surface(
                        color = AbihaniRed,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "Verified Seller",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Text(
                text = post.productName,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "${post.currencyCode} ${String.format("%,.2f", post.priceAmount)}",
                color = Color(0xFFFF6B81),
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleMedium
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = "Product Location",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = post.productLocation,
                    color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (post.description.isNotBlank()) {
                Text(
                    text = post.description,
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(4.dp))

            if (post.sellerApproved) {
                Button(
                    onClick = onBuyWhatsApp,
                    colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.ShoppingBag, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Buy on WhatsApp", color = Color.White, fontWeight = FontWeight.Bold)
                }
            } else {
                Surface(
                    color = Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "Official WhatsApp Checkout: Pending Seller Approval",
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaPlaceholderSurface(url: String, label: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF23262F), Color(0xFF12141A))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Icon(
                imageVector = Icons.Filled.PhotoLibrary,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.45f),
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(label, color = Color.White.copy(alpha = 0.8f), fontWeight = FontWeight.SemiBold)
            if (url.isNotBlank()) {
                Text(
                    text = url,
                    color = Color.White.copy(alpha = 0.45f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/discover/DiscoverScreen.kt"
package com.abihani.express.features.discover

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abihani.express.core.model.ProductPost
import com.abihani.express.core.ui.AbihaniRed

@Composable
fun DiscoverScreen(
    posts: List<ProductPost>,
    onSelectPost: (ProductPost) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    val categories = listOf("All", "Fashion", "Electronics", "Home", "Beauty", "Food", "General")

    val filtered = remember(posts, query, selectedCategory) {
        posts.filter { post ->
            val matchesCat = selectedCategory == "All" ||
                post.category.equals(selectedCategory, ignoreCase = true)
            val q = query.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                post.productName.lowercase().contains(q) ||
                post.description.lowercase().contains(q) ||
                post.productLocation.lowercase().contains(q) ||
                post.sellerName.lowercase().contains(q)
            matchesCat && matchesQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        Text(
            text = "Discover",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search products, sellers, or product locations...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories) { cat ->
                val isSelected = selectedCategory == cat
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AbihaniRed,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize()) {
                Text(
                    text = "No matching products or locations found.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp)
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(filtered, key = { it.id }) { post ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectPost(post) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = post.productName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${post.currencyCode} ${String.format("%,.0f", post.priceAmount)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AbihaniRed
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row {
                                Icon(
                                    Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${post.productLocation} · Seller: ${post.sellerName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/create/CreatePostScreen.kt"
package com.abihani.express.features.create

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abihani.express.core.config.AppConfig
import com.abihani.express.core.ui.AbihaniRed

@Composable
fun CreatePostScreen(
    isAuthenticated: Boolean,
    isPublishing: Boolean,
    uploadProgress: Float,
    statusMessage: String?,
    onRequireAuth: () -> Unit,
    onPublishPost: (
        mediaType: String,
        selectedUris: List<Uri>,
        productName: String,
        description: String,
        priceAmount: Double,
        currencyCode: String,
        productLocation: String,
        category: String
    ) -> Unit
) {
    var mediaType by remember { mutableStateOf("photo") }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var productName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("NGN") }
    var productLocation by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("General") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        selectedUris = uris.take(AppConfig.MAX_PHOTOS_PER_POST)
    }

    val singleVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        selectedUris = if (uri != null) listOf(uri) else emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Create Listing",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Every registered account can publish posts. Up to 5 photos or 1 video per listing.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(
                selected = mediaType == "photo",
                onClick = {
                    mediaType = "photo"
                    selectedUris = selectedUris.take(AppConfig.MAX_PHOTOS_PER_POST)
                },
                label = { Text("Photos (Max 5)") }
            )
            FilterChip(
                selected = mediaType == "video",
                onClick = {
                    mediaType = "video"
                    selectedUris = selectedUris.take(AppConfig.MAX_VIDEOS_PER_POST)
                },
                label = { Text("Video (Max 1)") }
            )
        }

        OutlinedButton(
            onClick = {
                if (!isAuthenticated) {
                    onRequireAuth()
                } else if (mediaType == "photo") {
                    multiPhotoPicker.launch("image/*")
                } else {
                    singleVideoPicker.launch("video/*")
                }
            },
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(
                if (selectedUris.isEmpty()) {
                    if (mediaType == "photo") "Select Up to 5 Photos" else "Select 1 Video"
                } else {
                    "Selected ${selectedUris.size} ${if (mediaType == "photo") "photo(s)" else "video"} (Tap to change)"
                }
            )
        }

        OutlinedTextField(
            value = productName,
            onValueChange = { productName = it },
            label = { Text("Product Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it },
                label = { Text("Price *") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = currency,
                onValueChange = { currency = it },
                label = { Text("Currency") },
                singleLine = true,
                modifier = Modifier.width(110.dp)
            )
        }

        OutlinedTextField(
            value = productLocation,
            onValueChange = { productLocation = it },
            label = { Text("Actual Product Location *") },
            placeholder = { Text("e.g., Wuse II, Abuja or Ikeja, Lagos") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = category,
            onValueChange = { category = it },
            label = { Text("Category") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Product Description") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        if (isPublishing) {
            LinearProgressIndicator(
                progress = { uploadProgress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = AbihaniRed
            )
            Text(
                text = "Publishing listing... ${(uploadProgress * 100).toInt()}%",
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (validationError != null) {
            Text(validationError!!, color = AbihaniRed, style = MaterialTheme.typography.bodySmall)
        }

        if (statusMessage != null) {
            Text(statusMessage, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                if (!isAuthenticated) {
                    onRequireAuth()
                    return@Button
                }
                val price = priceText.toDoubleOrNull()
                if (productName.isBlank() || price == null || price < 0.0 || productLocation.isBlank()) {
                    validationError = "Please provide product name, valid non-negative price, and product location."
                    return@Button
                }
                validationError = null
                onPublishPost(
                    mediaType,
                    selectedUris,
                    productName,
                    description,
                    price,
                    currency,
                    productLocation,
                    category
                )
            },
            enabled = !isPublishing,
            colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Publish Listing", color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/activity/ActivityNotificationsScreen.kt"
package com.abihani.express.features.activity

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abihani.express.core.model.NotificationItem
import com.abihani.express.core.ui.AbihaniRed

@Composable
fun ActivityNotificationsScreen(
    isAuthenticated: Boolean,
    notifications: List<NotificationItem>,
    onRequireAuth: () -> Unit,
    onMarkRead: (NotificationItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        Text(
            text = "Activity & Notifications",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))

        if (!isAuthenticated) {
            Text(
                text = "Sign in to view likes, comments, follows, seller updates, and notifications.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onRequireAuth,
                colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed)
            ) {
                Text("Sign In / Register")
            }
            return
        }

        if (notifications.isEmpty()) {
            Text(
                text = "No activity yet. Likes, comments, follows, and updates will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(notifications, key = { it.id }) { item ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (!item.isRead)
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onMarkRead(item) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = item.title,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = item.body,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/profile/ProfileAndSellerScreen.kt"
package com.abihani.express.features.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abihani.express.core.config.AppConfig
import com.abihani.express.core.model.ProductPost
import com.abihani.express.core.model.SellerApplication
import com.abihani.express.core.model.UserProfile
import com.abihani.express.core.ui.AbihaniRed

@Composable
fun ProfileAndSellerScreen(
    currentUser: UserProfile?,
    myApplication: SellerApplication?,
    userPosts: List<ProductPost>,
    statusMessage: String?,
    onOpenAuth: () -> Unit,
    onSignOut: () -> Unit,
    onSaveProfile: (fullName: String, username: String, bio: String, profileLocation: String, whatsappNumber: String) -> Unit,
    onApplySeller: (businessName: String, whatsappNumber: String, productLocation: String, categoryFocus: String, pitchNotes: String) -> Unit,
    onOpenAdminDashboard: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Profile & Seller Hub",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        if (currentUser == null) {
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Browsing as Guest",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "You can explore the marketplace freely. Create an account or sign in to like, comment, follow, publish listings, or apply as a seller.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = onOpenAuth,
                        colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed)
                    ) {
                        Text("Sign In / Create Account", color = Color.White)
                    }
                }
            }
            return
        }

        val isAdmin = AppConfig.isFounderAdmin(currentUser.email, currentUser.isAdmin)

        Card(shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(currentUser.displayName(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(currentUser.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isAdmin) {
                    Surface(color = AbihaniRed, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "FOUNDER & ADMINISTRATOR",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = "Followers: ${currentUser.followersCount} · Following: ${currentUser.followingCount} · Listings: ${userPosts.size}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = if (currentUser.isSellerApproved)
                        "Seller Status: Approved (Official Buy on WhatsApp Enabled)"
                    else
                        "Seller Status: Standard Publisher (Can publish posts; apply for official WhatsApp checkout)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (isAdmin) {
            Button(
                onClick = onOpenAdminDashboard,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open Founder & Admin Dashboard")
            }
        }

        var fullName by remember(currentUser.id) { mutableStateOf(currentUser.fullName) }
        var username by remember(currentUser.id) { mutableStateOf(currentUser.username ?: "") }
        var bio by remember(currentUser.id) { mutableStateOf(currentUser.bio) }
        var profileLocation by remember(currentUser.id) { mutableStateOf(currentUser.profileLocation) }
        var whatsapp by remember(currentUser.id) { mutableStateOf(currentUser.whatsappNumber) }

        Card(shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Account & Profile Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = profileLocation, onValueChange = { profileLocation = it }, label = { Text("Profile Location (City / State)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("WhatsApp Number (with country code)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = { onSaveProfile(fullName, username, bio, profileLocation, whatsapp) },
                    colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed)
                ) {
                    Text("Save Profile", color = Color.White)
                }
            }
        }

        var bizName by remember { mutableStateOf(myApplication?.businessName ?: "") }
        var bizWhatsapp by remember { mutableStateOf(myApplication?.whatsappNumber ?: currentUser.whatsappNumber) }
        var bizLocation by remember { mutableStateOf(myApplication?.productLocation ?: currentUser.profileLocation) }
        var bizCategory by remember { mutableStateOf(myApplication?.categoryFocus ?: "General") }
        var bizNotes by remember { mutableStateOf(myApplication?.pitchNotes ?: "") }

        Card(shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Seller Approval Application", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (myApplication != null) {
                    Text(
                        text = "Latest Application Status: ${myApplication.status.uppercase()}",
                        fontWeight = FontWeight.SemiBold,
                        color = AbihaniRed
                    )
                    if (!myApplication.reviewerNotes.isNullOrBlank()) {
                        Text("Reviewer Note: ${myApplication.reviewerNotes}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                OutlinedTextField(value = bizName, onValueChange = { bizName = it }, label = { Text("Business / Store Name *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bizWhatsapp, onValueChange = { bizWhatsapp = it }, label = { Text("Seller WhatsApp Contact *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bizLocation, onValueChange = { bizLocation = it }, label = { Text("Primary Product Location *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bizCategory, onValueChange = { bizCategory = it }, label = { Text("Category Focus") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bizNotes, onValueChange = { bizNotes = it }, label = { Text("What do you sell?") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        if (bizName.isNotBlank() && bizWhatsapp.isNotBlank() && bizLocation.isNotBlank()) {
                            onApplySeller(bizName, bizWhatsapp, bizLocation, bizCategory, bizNotes)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed)
                ) {
                    Text(if (myApplication == null) "Submit Seller Application" else "Update Application", color = Color.White)
                }
            }
        }

        if (statusMessage != null) {
            Text(statusMessage, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        }

        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
            Text("Sign Out")
        }
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/auth/AuthScreen.kt"
package com.abihani.express.features.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.abihani.express.core.ui.AbihaniRed

@Composable
fun AuthScreen(
    isLoading: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    onSignIn: (email: String, password: String) -> Unit,
    onSignUp: (email: String, password: String, fullName: String) -> Unit,
    onResetPassword: (email: String) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableIntStateOf(0) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = when (mode) {
                        0 -> "Sign In to Abihani Express"
                        1 -> "Create Account"
                        else -> "Recover Password"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onDismiss) { Text("Browse") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("Login") })
                FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("Register") })
                FilterChip(selected = mode == 2, onClick = { mode = 2 }, label = { Text("Reset Password") })
            }

            if (mode == 1) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Full Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email Address") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (mode != 2) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (errorMessage != null) {
                Text(errorMessage, color = AbihaniRed, style = MaterialTheme.typography.bodySmall)
            }
            if (infoMessage != null) {
                Text(infoMessage, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    when (mode) {
                        0 -> onSignIn(email, password)
                        1 -> onSignUp(email, password, fullName)
                        else -> onResetPassword(email)
                    }
                },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
                } else {
                    Text(
                        when (mode) {
                            0 -> "Sign In"
                            1 -> "Create Account"
                            else -> "Send Recovery Email"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/features/admin/AdminDashboardScreen.kt"
package com.abihani.express.features.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abihani.express.core.model.ProductPost
import com.abihani.express.core.model.SellerApplication
import com.abihani.express.core.ui.AbihaniRed

@Composable
fun AdminDashboardScreen(
    applications: List<SellerApplication>,
    posts: List<ProductPost>,
    onReviewApplication: (SellerApplication, decision: String, notes: String) -> Unit,
    onToggleHidePost: (ProductPost) -> Unit,
    onSuspendUser: (userId: String, suspend: Boolean) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "Founder & Admin Console",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onBack) { Text("Close") }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(
                    text = "Seller Applications (${applications.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(applications, key = { it.id }) { appItem ->
                var notes by remember(appItem.id) { mutableStateOf(appItem.reviewerNotes ?: "") }
                Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(appItem.businessName, fontWeight = FontWeight.Bold)
                        Text("WhatsApp: ${appItem.whatsappNumber} · Location: ${appItem.productLocation}", style = MaterialTheme.typography.bodySmall)
                        Text("Status: ${appItem.status.uppercase()}", color = AbihaniRed, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Reviewer Notes") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onReviewApplication(appItem, "approved", notes) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Text("Approve", color = Color.White)
                            }
                            OutlinedButton(
                                onClick = { onReviewApplication(appItem, "rejected", notes) }
                            ) {
                                Text("Reject")
                            }
                            TextButton(
                                onClick = { onSuspendUser(appItem.userId, true) }
                            ) {
                                Text("Suspend User", color = AbihaniRed)
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Listing Moderation (${posts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(posts, key = { "mod_${it.id}" }) { post ->
                Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(post.productName, fontWeight = FontWeight.SemiBold)
                            Text("${post.sellerName} · ${post.productLocation}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onToggleHidePost(post) }) {
                            Text(if (post.isHidden) "Unhide" else "Hide", color = AbihaniRed)
                        }
                    }
                }
            }
        }
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/AbihaniApplication.kt"
package com.abihani.express

import android.app.Application
import com.abihani.express.core.network.SupabaseApiClient

class AbihaniApplication : Application() {
    lateinit var apiClient: SupabaseApiClient
        private set

    override fun onCreate() {
        super.onCreate()
        apiClient = SupabaseApiClient(applicationContext)
    }
}
EOF

cat << 'EOF' > "${PROJECT_DIR}/app/src/main/java/com/abihani/express/MainActivity.kt"
package com.abihani.express

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.abihani.express.core.config.AppConfig
import com.abihani.express.core.model.*
import com.abihani.express.core.ranking.FeedRankingEngine
import com.abihani.express.core.ui.AbihaniRed
import com.abihani.express.core.ui.AbihaniTheme
import com.abihani.express.features.activity.ActivityNotificationsScreen
import com.abihani.express.features.admin.AdminDashboardScreen
import com.abihani.express.features.auth.AuthScreen
import com.abihani.express.features.create.CreatePostScreen
import com.abihani.express.features.discover.DiscoverScreen
import com.abihani.express.features.feed.MarketFeedScreen
import com.abihani.express.features.profile.ProfileAndSellerScreen
import kotlinx.coroutines.launch
import java.util.UUID

enum class NavDestination(val label: String, val icon: ImageVector) {
    MARKET("Market", Icons.Filled.LocalMall),
    DISCOVER("Discover", Icons.Filled.Explore),
    CREATE("Create", Icons.Filled.AddCircle),
    ACTIVITY("Activity", Icons.Filled.Notifications),
    PROFILE("Profile", Icons.Filled.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as AbihaniApplication

        setContent {
            val scope = rememberCoroutineScope()
            val api = app.apiClient
            val context = LocalContext.current

            var currentDestination by remember { mutableStateOf(NavDestination.MARKET) }
            var showAuthSheet by remember { mutableStateOf(false) }
            var showAdminSheet by remember { mutableStateOf(false) }

            var session by remember { mutableStateOf(api.getSession()) }
            var currentUser by remember { mutableStateOf<UserProfile?>(null) }
            var mySellerApp by remember { mutableStateOf<SellerApplication?>(null) }
            var adminApplications by remember { mutableStateOf<List<SellerApplication>>(emptyList()) }

            var rawPosts by remember { mutableStateOf<List<ProductPost>>(emptyList()) }
            var followedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
            var notifications by remember { mutableStateOf<List<NotificationItem>>(emptyList()) }

            var isLoadingFeed by remember { mutableStateOf(true) }
            var feedError by remember { mutableStateOf<String?>(null) }

            var authLoading by remember { mutableStateOf(false) }
            var authError by remember { mutableStateOf<String?>(null) }
            var authInfo by remember { mutableStateOf<String?>(null) }

            var isPublishing by remember { mutableStateOf(false) }
            var uploadProgress by remember { mutableFloatStateOf(0f) }
            var createStatus by remember { mutableStateOf<String?>(null) }
            var profileStatus by remember { mutableStateOf<String?>(null) }

            var activeCommentPost by remember { mutableStateOf<ProductPost?>(null) }
            var postComments by remember { mutableStateOf<List<PostComment>>(emptyList()) }
            var commentInput by remember { mutableStateOf("") }

            fun refreshAllData() {
                scope.launch {
                    isLoadingFeed = true
                    feedError = null
                    val activeSession = api.getSession()
                    session = activeSession

                    if (activeSession != null && activeSession.userId.isNotBlank()) {
                        api.getProfile(activeSession.userId).onSuccess { prof ->
                            currentUser = prof
                            if (AppConfig.isFounderAdmin(prof.email, prof.isAdmin)) {
                                api.adminFetchSellerApplications().onSuccess { adminApplications = it }
                            }
                        }
                        followedIds = api.getFollowedSellerIds(activeSession.userId)
                        api.getMySellerApplication(activeSession.userId).onSuccess { mySellerApp = it }
                        api.fetchNotifications(activeSession.userId).onSuccess { notifications = it }
                    } else {
                        currentUser = null
                        followedIds = emptySet()
                        mySellerApp = null
                        notifications = emptyList()
                    }

                    api.fetchPostsWithSellers(activeSession?.userId)
                        .onSuccess { rawPosts = it }
                        .onFailure { feedError = it.message ?: "Failed to load feed" }

                    isLoadingFeed = false
                }
            }

            LaunchedEffect(Unit) {
                refreshAllData()
            }

            val forYouRanked = remember(rawPosts, followedIds) {
                FeedRankingEngine.rankForYou(rawPosts, followedIds)
            }
            val followingRanked = remember(rawPosts, followedIds) {
                FeedRankingEngine.rankFollowing(rawPosts, followedIds)
            }

            val isDarkFeed = currentDestination == NavDestination.MARKET && !showAuthSheet && !showAdminSheet

            AbihaniTheme(darkTheme = isDarkFeed) {
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            NavDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = AbihaniRed,
                                        selectedTextColor = AbihaniRed,
                                        indicatorColor = AbihaniRed.copy(alpha = 0.14f)
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    androidx.compose.foundation.layout.Box(modifier = Modifier.padding(innerPadding)) {
                        when (currentDestination) {
                            NavDestination.MARKET -> {
                                MarketFeedScreen(
                                    forYouPosts = forYouRanked,
                                    followingPosts = followingRanked,
                                    isLoading = isLoadingFeed,
                                    errorMessage = feedError,
                                    isAuthenticated = session != null && !session?.accessToken.isNullOrBlank(),
                                    onRefresh = { refreshAllData() },
                                    onRequireAuth = { showAuthSheet = true },
                                    onToggleLike = { post ->
                                        val uid = session?.userId ?: return@MarketFeedScreen
                                        scope.launch {
                                            api.toggleLike(uid, post.id, post.isLikedByMe).onSuccess {
                                                refreshAllData()
                                            }
                                        }
                                    },
                                    onToggleFollow = { post ->
                                        val uid = session?.userId ?: return@MarketFeedScreen
                                        scope.launch {
                                            api.toggleFollow(uid, post.authorId, post.isFollowedByMe).onSuccess {
                                                refreshAllData()
                                            }
                                        }
                                    },
                                    onOpenComments = { post ->
                                        activeCommentPost = post
                                        scope.launch {
                                            api.fetchComments(post.id).onSuccess { postComments = it }
                                        }
                                    },
                                    onOpenSellerProfile = {
                                        currentDestination = NavDestination.DISCOVER
                                    },
                                    onTrackWatchTime = { post, watchMs, completed ->
                                        scope.launch {
                                            api.recordEngagementEvent(
                                                postId = post.id,
                                                userId = session?.userId,
                                                eventType = "watch_session",
                                                watchDurationMs = watchMs,
                                                completedVideo = completed
                                            )
                                        }
                                    }
                                )
                            }

                            NavDestination.DISCOVER -> {
                                DiscoverScreen(
                                    posts = rawPosts,
                                    onSelectPost = { currentDestination = NavDestination.MARKET }
                                )
                            }

                            NavDestination.CREATE -> {
                                CreatePostScreen(
                                    isAuthenticated = session != null && !session?.accessToken.isNullOrBlank(),
                                    isPublishing = isPublishing,
                                    uploadProgress = uploadProgress,
                                    statusMessage = createStatus,
                                    onRequireAuth = { showAuthSheet = true },
                                    onPublishPost = { mediaType, uris, name, desc, price, curr, loc, cat ->
                                        val uid = session?.userId ?: return@CreatePostScreen
                                        scope.launch {
                                            isPublishing = true
                                            uploadProgress = 0.1f
                                            createStatus = null
                                            val uploadedUrls = mutableListOf<String>()

                                            uris.forEachIndexed { index, uri ->
                                                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                                if (bytes != null) {
                                                    val ext = if (mediaType == "video") "mp4" else "jpg"
                                                    val mime = if (mediaType == "video") "video/mp4" else "image/jpeg"
                                                    val path = "$uid/${UUID.randomUUID()}.$ext"
                                                    api.uploadFileToBucket(
                                                        bucket = AppConfig.BUCKET_MEDIA_POSTS,
                                                        objectPath = path,
                                                        bytes = bytes,
                                                        mimeType = mime,
                                                        onProgress = { p ->
                                                            val base = index.toFloat() / uris.size.coerceAtLeast(1)
                                                            uploadProgress = (base + (p / uris.size.coerceAtLeast(1))) * 0.85f
                                                        }
                                                    ).onSuccess { url -> uploadedUrls.add(url) }
                                                }
                                            }

                                            val finalMediaUrls = if (uploadedUrls.isNotEmpty()) {
                                                uploadedUrls
                                            } else {
                                                listOf("${AppConfig.SUPABASE_URL}/storage/v1/object/public/${AppConfig.BUCKET_MEDIA_POSTS}/$uid/listing_${UUID.randomUUID()}.jpg")
                                            }

                                            uploadProgress = 0.92f
                                            api.createPost(
                                                authorId = uid,
                                                mediaType = mediaType,
                                                mediaUrls = finalMediaUrls,
                                                productName = name,
                                                description = desc,
                                                priceAmount = price,
                                                currencyCode = curr,
                                                productLocation = loc,
                                                category = cat
                                            ).onSuccess {
                                                uploadProgress = 1f
                                                createStatus = "Listing published successfully!"
                                                refreshAllData()
                                                currentDestination = NavDestination.MARKET
                                            }.onFailure {
                                                createStatus = it.message ?: "Failed to publish listing"
                                            }

                                            isPublishing = false
                                        }
                                    }
                                )
                            }

                            NavDestination.ACTIVITY -> {
                                ActivityNotificationsScreen(
                                    isAuthenticated = session != null && !session?.accessToken.isNullOrBlank(),
                                    notifications = notifications,
                                    onRequireAuth = { showAuthSheet = true },
                                    onMarkRead = { item ->
                                        scope.launch {
                                            api.markNotificationRead(item.id).onSuccess { refreshAllData() }
                                        }
                                    }
                                )
                            }

                            NavDestination.PROFILE -> {
                                ProfileAndSellerScreen(
                                    currentUser = currentUser,
                                    myApplication = mySellerApp,
                                    userPosts = rawPosts.filter { it.authorId == currentUser?.id },
                                    statusMessage = profileStatus,
                                    onOpenAuth = { showAuthSheet = true },
                                    onSignOut = {
                                        api.signOut()
                                        refreshAllData()
                                    },
                                    onSaveProfile = { fullName, username, bio, profileLoc, whatsapp ->
                                        val prof = currentUser ?: return@ProfileAndSellerScreen
                                        scope.launch {
                                            api.updateProfile(
                                                prof.copy(
                                                    fullName = fullName,
                                                    username = username.ifBlank { null },
                                                    bio = bio,
                                                    profileLocation = profileLoc,
                                                    whatsappNumber = whatsapp
                                                )
                                            ).onSuccess {
                                                currentUser = it
                                                profileStatus = "Profile updated."
                                            }.onFailure {
                                                profileStatus = it.message ?: "Could not save profile"
                                            }
                                        }
                                    },
                                    onApplySeller = { bizName, whatsapp, prodLoc, catFocus, notes ->
                                        val uid = session?.userId ?: return@ProfileAndSellerScreen
                                        scope.launch {
                                            api.submitSellerApplication(
                                                SellerApplication(
                                                    userId = uid,
                                                    businessName = bizName,
                                                    whatsappNumber = whatsapp,
                                                    productLocation = prodLoc,
                                                    categoryFocus = catFocus,
                                                    pitchNotes = notes
                                                )
                                            ).onSuccess {
                                                mySellerApp = it
                                                profileStatus = "Seller application submitted for review."
                                            }.onFailure {
                                                profileStatus = it.message ?: "Application submission failed"
                                            }
                                        }
                                    },
                                    onOpenAdminDashboard = {
                                        scope.launch {
                                            api.adminFetchSellerApplications().onSuccess { adminApplications = it }
                                            showAdminSheet = true
                                        }
                                    }
                                )
                            }
                        }

                        if (activeCommentPost != null) {
                            ModalBottomSheet(onDismissRequest = { activeCommentPost = null }) {
                                androidx.compose.foundation.layout.Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = androidx.compose.foundation.layout.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Comments on ${activeCommentPost!!.productName}",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    postComments.forEach { c ->
                                        Text("${c.authorName}: ${c.content}", style = MaterialTheme.typography.bodyMedium)
                                    }
                                    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = commentInput,
                                            onValueChange = { commentInput = it },
                                            placeholder = { Text("Add a comment...") },
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                val uid = session?.userId
                                                if (uid.isNullOrBlank()) {
                                                    activeCommentPost = null
                                                    showAuthSheet = true
                                                } else if (commentInput.isNotBlank()) {
                                                    val postId = activeCommentPost!!.id
                                                    val textToSend = commentInput
                                                    commentInput = ""
                                                    scope.launch {
                                                        api.addComment(postId, uid, textToSend).onSuccess {
                                                            api.fetchComments(postId).onSuccess { postComments = it }
                                                            refreshAllData()
                                                        }
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed)
                                        ) {
                                            Text("Post")
                                        }
                                    }
                                }
                            }
                        }

                        if (showAuthSheet) {
                            AuthScreen(
                                isLoading = authLoading,
                                errorMessage = authError,
                                infoMessage = authInfo,
                                onSignIn = { email, pass ->
                                    scope.launch {
                                        authLoading = true; authError = null; authInfo = null
                                        api.signInWithEmail(email, pass)
                                            .onSuccess {
                                                showAuthSheet = false
                                                refreshAllData()
                                            }
                                            .onFailure { authError = it.message }
                                        authLoading = false
                                    }
                                },
                                onSignUp = { email, pass, fullName ->
                                    scope.launch {
                                        authLoading = true; authError = null; authInfo = null
                                        api.signUpWithEmail(email, pass, fullName)
                                            .onSuccess { sess ->
                                                if (sess.accessToken.isNotBlank()) {
                                                    showAuthSheet = false
                                                    refreshAllData()
                                                } else {
                                                    authInfo = "Verification email sent via Resend/Supabase. Verify your email, then sign in."
                                                }
                                            }
                                            .onFailure { authError = it.message }
                                        authLoading = false
                                    }
                                },
                                onResetPassword = { email ->
                                    scope.launch {
                                        authLoading = true; authError = null; authInfo = null
                                        api.requestPasswordReset(email)
                                            .onSuccess { authInfo = "Password recovery email sent." }
                                            .onFailure { authError = it.message }
                                        authLoading = false
                                    }
                                },
                                onDismiss = { showAuthSheet = false }
                            )
                        }

                        if (showAdminSheet && AppConfig.isFounderAdmin(currentUser?.email, currentUser?.isAdmin == true)) {
                            AdminDashboardScreen(
                                applications = adminApplications,
                                posts = rawPosts,
                                onReviewApplication = { appItem, decision, notes ->
                                    scope.launch {
                                        api.adminReviewSellerApplication(
                                            applicationId = appItem.id,
                                            targetUserId = appItem.userId,
                                            whatsappNumber = appItem.whatsappNumber,
                                            decision = decision,
                                            reviewerNotes = notes
                                        ).onSuccess {
                                            api.adminFetchSellerApplications().onSuccess { adminApplications = it }
                                            refreshAllData()
                                        }
                                    }
                                },
                                onToggleHidePost = { post ->
                                    scope.launch {
                                        api.adminModeratePost(post.id, !post.isHidden).onSuccess { refreshAllData() }
                                    }
                                },
                                onSuspendUser = { userId, suspend ->
                                    scope.launch {
                                        api.adminModerateUserSuspension(userId, suspend).onSuccess { refreshAllData() }
                                    }
                                },
                                onBack = { showAdminSheet = false }
                            )
                        }
                    }
                }
            }
        }
    }
}
EOF

if command -v supabase >/dev/null 2>&1 && [ -n "${SUPABASE_PROJECT_REF}" ] && [[ "${SUPABASE_PROJECT_REF}" != *"YOUR-PROJECT-REF"* ]]; then
    log_info "Supabase CLI and project ref (${SUPABASE_PROJECT_REF}) detected."
    supabase link --project-ref "${SUPABASE_PROJECT_REF}" || log_warn "Run 'supabase login' first if prompted for authentication."
    supabase db push || log_warn "Could not push DB migration automatically; run 'supabase db push' after authenticating."
    supabase functions deploy review-seller-application || true
    supabase functions deploy send-notification || true
else
    log_warn "Supabase project ref or CLI auth not yet configured for remote push. Schema and Edge Functions are ready in supabase/."
fi

APK_BUILT=""
if [ -d "${ANDROID_HOME}/platform-tools" ]; then
    log_info "Building debug APK..."
    if [ ! -f "${PROJECT_DIR}/gradlew" ]; then
        gradle wrapper --gradle-version 8.7 || true
    fi
    if [ -f "${PROJECT_DIR}/gradlew" ]; then
        chmod +x "${PROJECT_DIR}/gradlew"
        ./gradlew assembleDebug --no-daemon || log_warn "Gradle build encountered an issue; check SDK/build-tools paths and dependencies."
        if [ -f "${PROJECT_DIR}/app/build/outputs/apk/debug/app-debug.apk" ]; then
            APK_BUILT="${PROJECT_DIR}/app/build/outputs/apk/debug/app-debug.apk"
            log_ok "Debug APK built at: ${APK_BUILT}"
        fi
    fi
else
    log_warn "Android SDK not installed in Termux yet; skipping APK compile."
fi

log_info "Initializing Git repository and preparing push to ${REMOTE_REPO}..."
if [ ! -d "${PROJECT_DIR}/.git" ]; then
    git init
    git branch -M main
fi

if ! git remote get-url origin >/dev/null 2>&1; then
    git remote add origin "${REMOTE_REPO}"
else
    git remote set-url origin "${REMOTE_REPO}"
fi

git add .
if git diff --cached --quiet; then
    log_info "No new staged changes to commit."
else
    git commit -m "feat: build Abihani Express v1 native Android social marketplace and Supabase backend"
fi

if git push -u origin main; then
    log_ok "Pushed source code to ${REMOTE_REPO} (main)."
else
    log_warn "Git push requires your authenticated Git credentials/PAT or SSH key in Termux. Run: git push -u origin main"
fi

log_ok "Abihani Express setup script completed."
[ -n "$APK_BUILT" ] && echo -e "${GREEN}APK Location:${NC} $APK_BUILT"
