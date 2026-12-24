# XtreamGO — Production Full-Stack Architecture & Folder Structure

```text
xtreamgo/
├── db/
│   ├── schema.sql                        # PostgreSQL 15+ schema (90k+ catalog, providers, anime, live_tv_channels)
│   └── migrations/
├── public/
│   └── assets/aistudio/                  # Attached platform logos (JioHotstar, Disney+, Zee5, SunNXT, SonyLIV)
├── src/
│   ├── app/
│   │   ├── layout.tsx                    # Dark-cinema root layout (My List replaces Downloads)
│   │   ├── page.tsx                      # Home: Hero Banner -> Browse by Platform -> Catalog Rails
│   │   ├── explore/page.tsx              # /explore?provider={slug}&genre=&year=&type=&q=
│   │   ├── anime/page.tsx                # Dedicated Anime Tab (movies + season/episode vidsrc selector)
│   │   ├── live-tv/page.tsx              # Live TV Tab (minimal header, pure vertical scroll, 3-col mobile / 4-col desktop)
│   │   ├── my-list/page.tsx              # My List (Watchlist + Continue Watching)
│   │   ├── watch/[id]/page.tsx           # Detail page with "Primary Platform" badge & <XtreamPlayer />
│   │   ├── admin/                        # Isolated server-guarded Admin Console (never linked in Android viewer app)
│   │   │   ├── page.tsx                  # Providers, Primary Overrides, M3U8 Import/Preview, Source Audits
│   │   │   ├── loading.tsx               # Admin route loading skeleton
│   │   │   └── error.tsx                 # Admin error boundary (zero redirect loops)
│   │   └── api/
│   │       ├── catalog/route.ts          # GET /api/catalog (cursor-paginated, primary_provider_id + anime support)
│   │       ├── providers/route.ts        # GET /api/providers (featured + "Other / Unassigned" fallback)
│   │       ├── live-tv/route.ts          # GET /api/live-tv (active IN/NP/INTL channels, vertical scroll, no pagination)
│   │       ├── resolve/route.ts          # POST /api/resolve (vidsrc-only for movie/tv/anime, supportsOfflineDownload: false)
│   │       └── admin/
│   │           ├── health/route.ts       # GET /api/admin/health (DB, cache, provider & channel diagnostics)
│   │           ├── providers/route.ts    # CRUD + sort_order for providers (adminGuard protected)
│   │           ├── overrides/route.ts    # Manual primary_provider_id override endpoint
│   │           ├── m3u8/route.ts         # POST /api/admin/m3u8 (preview & commit parsed M3U8 playlists)
│   │           └── audits/route.ts       # Source / IMDb-TMDB fallback audit endpoint
│   ├── components/
│   │   ├── PlatformLogoRail.tsx          # Horizontal OTT rail immediately below Hero Banner + disclaimer
│   │   ├── XtreamPlayer.tsx              # Sandboxed vidsrc iframe + "Streaming only" + IMDb/TMDB fallback
│   │   ├── AnimeTab.tsx                  # Dedicated Anime movies & series view with season/episode picker
│   │   ├── LiveTVTab.tsx                 # Minimal header + grid-cols-3 lg:grid-cols-4 glassmorphic 16:10 grid
│   │   └── LiveTVPlayerModal.tsx         # hls.js + native <video> fallback + quick channel switching
│   ├── lib/
│   │   ├── vidsrc.ts                     # buildVidsrcEmbedUrl() + strict IMDb/TMDB validation & fallback builder
│   │   ├── streamResolver.ts             # Unified resolver delegating movie/tv/anime strictly to vidsrc
│   │   ├── m3u8Parser.ts                 # parseM3U8Playlist() with strict URL/country/category validation
│   │   └── adminGuard.ts                 # Case-insensitive isAdminUser(), session cookie & origin checks
│   └── services/
│       └── catalogApi.ts                 # Parameterized PostgreSQL service layer + TTL cache
└── .env.example                          # DATABASE_URL=, REDIS_URL=, TMDB_API_KEY=, ADMIN_EMAILS=, SESSION_SECRET=
```
