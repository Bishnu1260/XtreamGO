-- =============================================================================
-- XtreamGO Scalable OTT Catalog Schema (PostgreSQL 15+)
-- Supports 90,000+ catalog items (movie, tv, anime, plus separate licensed assets),
-- primary OTT platform categorization, vidsrc-only embed compliance, and Live TV.
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- 1. Platform / Network Providers (Browse by Platform rail + Primary Platform badge)
CREATE TABLE IF NOT EXISTS providers (
    id          SMALLSERIAL PRIMARY KEY,
    name        VARCHAR(80) NOT NULL,
    slug        VARCHAR(64) NOT NULL UNIQUE,
    logo_url    TEXT NOT NULL DEFAULT '',
    sort_order  SMALLINT NOT NULL DEFAULT 100,
    is_featured BOOLEAN NOT NULL DEFAULT FALSE,
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Seed the 5 featured platform providers using exact attached logo assets + Other / Unassigned fallback
INSERT INTO providers (name, slug, logo_url, sort_order, is_featured, is_active) VALUES
    ('JioHotstar',         'jiohotstar', '/assets/aistudio/IMG_666c6635-ec9e-45cd-8ef4-9b1fb4551990_f4f5b3a9.jpg', 1, TRUE,  TRUE),
    ('Disney+',            'disney',     '/assets/aistudio/IMG_56409045-65fa-4627-94cb-5b18a95f6713_a0deb401.jpg', 2, TRUE,  TRUE),
    ('Zee5',               'zee5',       '/assets/aistudio/IMG_d68c5d11-bb06-4b21-83b4-76fde6ab545d_ca9f642e.png', 3, TRUE,  TRUE),
    ('SunNXT',             'sunnxt',     '/assets/aistudio/IMG_0f7e35ee-7bcd-4a1e-9b7f-89fbc9b817ba_4fe4171e.jpg', 4, TRUE,  TRUE),
    ('SonyLIV',            'sonyliv',    '/assets/aistudio/IMG_8bfa042b-7113-4e9e-a13b-89c32ec94d6d_18c18c18.jpg', 5, TRUE,  TRUE),
    ('Other / Unassigned', 'other',      '',                                                                       999, FALSE, TRUE)
ON CONFLICT (slug) DO UPDATE SET
    name = EXCLUDED.name,
    logo_url = EXCLUDED.logo_url,
    sort_order = EXCLUDED.sort_order,
    is_featured = EXCLUDED.is_featured;

-- 2. Core Media Items (Movies, TV Series, Anime, and separate licensed Shorts)
CREATE TABLE IF NOT EXISTS media_items (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    imdb_id                 VARCHAR(20) UNIQUE,                  -- e.g. 'tt1300854'
    tmdb_id                 INTEGER,                             -- e.g. 68721
    media_type              VARCHAR(16) NOT NULL
                            CHECK (media_type IN ('movie', 'tv', 'anime', 'short_drama')),
    is_anime_series         BOOLEAN NOT NULL DEFAULT FALSE,      -- distinguishes anime movie vs episodic anime
    title                   VARCHAR(300) NOT NULL,
    original_title          VARCHAR(300),
    overview                TEXT NOT NULL DEFAULT '',
    poster_url              TEXT,
    backdrop_url            TEXT,
    release_year            SMALLINT CHECK (release_year BETWEEN 1888 AND 2100),
    release_date            DATE,
    runtime_minutes         INTEGER DEFAULT 0,
    rating                  NUMERIC(3,1) DEFAULT 0.0 CHECK (rating BETWEEN 0.0 AND 10.0),
    popularity_score        DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    original_language       VARCHAR(16) DEFAULT 'en',
    -- Primary OTT Platform categorization (fallback to "other" provider row in app queries)
    primary_provider_id     SMALLINT REFERENCES providers(id) ON DELETE SET NULL,
    -- Strict Playback & Offline Compliance Guardrails
    source_provider         VARCHAR(32) NOT NULL DEFAULT 'vidsrc'
                            CHECK (source_provider IN ('vidsrc', 'direct_licensed')),
    playback_type           VARCHAR(16) NOT NULL DEFAULT 'iframe'
                            CHECK (playback_type IN ('iframe', 'hls', 'mp4')),
    stream_url              TEXT,
    fallback_embed_url      TEXT,
    supports_offline_dl     BOOLEAN NOT NULL DEFAULT FALSE,
    is_featured             BOOLEAN NOT NULL DEFAULT FALSE,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_media_tmdb_type UNIQUE (tmdb_id, media_type),
    -- vidsrc items MUST strictly use iframe embeds and NEVER allow offline downloads
    CONSTRAINT chk_vidsrc_compliance CHECK (
        source_provider <> 'vidsrc' OR (playback_type = 'iframe' AND supports_offline_dl = FALSE)
    ),
    -- Offline download entitlement is restricted exclusively to separately licensed direct assets
    CONSTRAINT chk_offline_requires_licensed_direct CHECK (
        supports_offline_dl = FALSE OR (source_provider = 'direct_licensed' AND playback_type IN ('hls', 'mp4'))
    )
);

-- Required high-volume indexes (90,000+ rows)
CREATE INDEX IF NOT EXISTS idx_media_primary_provider
    ON media_items (primary_provider_id, popularity_score DESC, id DESC)
    WHERE is_active = TRUE;
CREATE INDEX IF NOT EXISTS idx_media_type_release_year
    ON media_items (media_type, release_year DESC NULLS LAST, id DESC)
    WHERE is_active = TRUE;
CREATE INDEX IF NOT EXISTS idx_media_imdb_id
    ON media_items (imdb_id)
    WHERE imdb_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_media_tmdb_id
    ON media_items (tmdb_id, media_type)
    WHERE tmdb_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_media_title_trgm
    ON media_items USING GIN (title gin_trgm_ops);
CREATE INDEX IF NOT EXISTS idx_media_cursor_popularity
    ON media_items (is_active, popularity_score DESC, id DESC)
    WHERE is_active = TRUE;
CREATE INDEX IF NOT EXISTS idx_media_cursor_rating
    ON media_items (is_active, rating DESC, id DESC)
    WHERE is_active = TRUE;

-- 3. Normalized Media-to-Provider Mapping (Multi-platform availability + primary flag + region)
CREATE TABLE IF NOT EXISTS media_providers (
    media_item_id   UUID NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    provider_id     SMALLINT NOT NULL REFERENCES providers(id) ON DELETE CASCADE,
    is_primary      BOOLEAN NOT NULL DEFAULT FALSE,
    region          VARCHAR(8) NOT NULL DEFAULT 'IN',
    PRIMARY KEY (media_item_id, provider_id, region)
);
CREATE INDEX IF NOT EXISTS idx_media_providers_provider
    ON media_providers (provider_id, is_primary DESC, media_item_id);

-- 4. Seasons & Episodes (TV Series, Episodic Anime & Licensed Multi-Part Shorts)
CREATE TABLE IF NOT EXISTS seasons (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    media_item_id   UUID NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    season_number   INTEGER NOT NULL CHECK (season_number >= 0),
    title           VARCHAR(200) NOT NULL,
    overview        TEXT DEFAULT '',
    poster_url      TEXT,
    episode_count   INTEGER DEFAULT 0,
    air_date        DATE,
    UNIQUE (media_item_id, season_number)
);
CREATE INDEX IF NOT EXISTS idx_seasons_media ON seasons (media_item_id, season_number ASC);

CREATE TABLE IF NOT EXISTS episodes (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    season_id               UUID NOT NULL REFERENCES seasons(id) ON DELETE CASCADE,
    media_item_id           UUID NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    episode_number          INTEGER NOT NULL CHECK (episode_number >= 1),
    title                   VARCHAR(250) NOT NULL,
    overview                TEXT DEFAULT '',
    still_url               TEXT,
    duration_seconds        INTEGER DEFAULT 0,
    source_provider         VARCHAR(32) NOT NULL DEFAULT 'vidsrc'
                            CHECK (source_provider IN ('vidsrc', 'direct_licensed')),
    playback_type           VARCHAR(16) NOT NULL DEFAULT 'iframe'
                            CHECK (playback_type IN ('iframe', 'hls', 'mp4')),
    stream_url              TEXT,
    supports_offline_dl     BOOLEAN NOT NULL DEFAULT FALSE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (season_id, episode_number),
    CONSTRAINT chk_ep_vidsrc_compliance CHECK (
        source_provider <> 'vidsrc' OR (playback_type = 'iframe' AND supports_offline_dl = FALSE)
    ),
    CONSTRAINT chk_ep_offline_licensed CHECK (
        supports_offline_dl = FALSE OR (source_provider = 'direct_licensed' AND playback_type IN ('hls', 'mp4'))
    )
);
CREATE INDEX IF NOT EXISTS idx_episodes_media_order ON episodes (media_item_id, episode_number ASC);
CREATE INDEX IF NOT EXISTS idx_episodes_season_order ON episodes (season_id, episode_number ASC);

-- 5. Genres (normalized many-to-many)
CREATE TABLE IF NOT EXISTS genres (
    id      SMALLSERIAL PRIMARY KEY,
    slug    VARCHAR(64) NOT NULL UNIQUE,
    name    VARCHAR(80) NOT NULL
);

CREATE TABLE IF NOT EXISTS media_genres (
    media_item_id   UUID NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    genre_id        SMALLINT NOT NULL REFERENCES genres(id) ON DELETE CASCADE,
    PRIMARY KEY (media_item_id, genre_id)
);
CREATE INDEX IF NOT EXISTS idx_media_genres_genre ON media_genres (genre_id, media_item_id);

-- 6. Live TV Channels (Indian & Nepali M3U8 Playlists)
CREATE TABLE IF NOT EXISTS live_tv_channels (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name            VARCHAR(180) NOT NULL,
    slug            VARCHAR(180) NOT NULL UNIQUE,
    logo_url        TEXT NOT NULL DEFAULT '',
    stream_url      TEXT NOT NULL,
    country_code    VARCHAR(8) NOT NULL DEFAULT 'INTL'
                    CHECK (country_code IN ('IN', 'NP', 'INTL')),
    category        VARCHAR(64) NOT NULL DEFAULT 'Entertainment',
    sort_order      INTEGER NOT NULL DEFAULT 100,
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_live_tv_active_filter
    ON live_tv_channels (is_active, country_code, category, sort_order ASC, name ASC)
    WHERE is_active = TRUE;
CREATE INDEX IF NOT EXISTS idx_live_tv_name_trgm
    ON live_tv_channels USING GIN (name gin_trgm_ops);

-- 7. User Watch History (Continue Watching / Resume Playback)
CREATE TABLE IF NOT EXISTS watch_history (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             VARCHAR(128) NOT NULL,
    media_item_id       UUID NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    episode_id          UUID REFERENCES episodes(id) ON DELETE SET NULL,
    position_seconds    INTEGER NOT NULL DEFAULT 0 CHECK (position_seconds >= 0),
    duration_seconds    INTEGER NOT NULL DEFAULT 0 CHECK (duration_seconds >= 0),
    completed           BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, media_item_id)
);
CREATE INDEX IF NOT EXISTS idx_watch_history_user_recent ON watch_history (user_id, updated_at DESC);

-- 8. User My List / Watchlist
CREATE TABLE IF NOT EXISTS watchlist (
    user_id         VARCHAR(128) NOT NULL,
    media_item_id   UUID NOT NULL REFERENCES media_items(id) ON DELETE CASCADE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, media_item_id)
);
CREATE INDEX IF NOT EXISTS idx_watchlist_user_recent ON watchlist (user_id, created_at DESC);

-- 9. Admin Audit Log (Manual Primary Provider Overrides & M3U8 Imports)
CREATE TABLE IF NOT EXISTS admin_audit_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_email     VARCHAR(255) NOT NULL,
    action          VARCHAR(64) NOT NULL,
    target_type     VARCHAR(64) NOT NULL,
    target_id       VARCHAR(128),
    details         JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_admin_audit_recent ON admin_audit_logs (created_at DESC);
