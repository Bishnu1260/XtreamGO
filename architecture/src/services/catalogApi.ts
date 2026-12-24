/**
 * XtreamGO Scalable Catalog, Live TV & Admin API Service
 * Supports 90,000+ catalog items (movie, tv, anime) using parameterized PostgreSQL
 * queries, primary_provider_id categorization ("Other / Unassigned" fallback),
 * Live TV vertical-scroll filtering (no pagination), and server-guarded admin workflows.
 */

import type { Request, Response, Router } from "express";
import type { Pool } from "pg";
import { StreamResolver, StreamResolutionError, type MediaType } from "../lib/streamResolver";
import { parseM3U8Playlist } from "../lib/m3u8Parser";
import { evaluateAdminAccess, isAllowedRequestOrigin, type AuthenticatedSession } from "../lib/adminGuard";

export interface CacheAdapter {
  get(key: string): Promise<string | null>;
  set(key: string, value: string, ttlSeconds: number): Promise<void>;
  del?(key: string): Promise<void>;
}

export class InMemoryTtlCache implements CacheAdapter {
  private readonly map = new Map<string, { val: string; exp: number }>();
  constructor(private readonly maxKeys = 5000) {}

  async get(key: string): Promise<string | null> {
    const item = this.map.get(key);
    if (!item) return null;
    if (Date.now() > item.exp) {
      this.map.delete(key);
      return null;
    }
    return item.val;
  }

  async set(key: string, value: string, ttlSeconds: number): Promise<void> {
    if (this.map.size >= this.maxKeys) {
      const first = this.map.keys().next().value;
      if (first) this.map.delete(first);
    }
    this.map.set(key, { val: value, exp: Date.now() + ttlSeconds * 1000 });
  }

  async del(key: string): Promise<void> {
    this.map.delete(key);
  }
}

interface CursorPayload {
  v: number;
  id: string;
}

function encodeCursor(sortVal: number, id: string): string {
  return Buffer.from(JSON.stringify({ v: sortVal, id }), "utf8").toString("base64url");
}

function decodeCursor(raw?: string): CursorPayload | null {
  if (!raw || raw.length > 256) return null;
  try {
    const parsed = JSON.parse(Buffer.from(raw, "base64url").toString("utf8"));
    if (typeof parsed.v === "number" && Number.isFinite(parsed.v) && typeof parsed.id === "string") {
      return { v: parsed.v, id: parsed.id };
    }
  } catch {}
  return null;
}

const ALLOWED_SORT_MAP = {
  popular: { col: "m.popularity_score", cast: "float8" },
  latest: { col: "COALESCE(m.release_year, 0)", cast: "int4" },
  rating: { col: "COALESCE(m.rating, 0)", cast: "numeric" }
} as const;

export interface CatalogRouterOptions {
  cache?: CacheAdapter;
  resolveSession: (req: Request) => Promise<AuthenticatedSession | null>;
}

export function registerCatalogRoutes(router: Router, pool: Pool, opts: CatalogRouterOptions): Router {
  const cache = opts.cache ?? new InMemoryTtlCache();
  const resolver = new StreamResolver(process.env.TMDB_API_KEY, process.env.VIDSRC_BASE_HOST);

  const ensureAdmin = async (req: Request, res: Response): Promise<AuthenticatedSession | null> => {
    const webReq = new Request(`https://internal${req.originalUrl}`, {
      method: req.method,
      headers: req.headers as HeadersInit
    });
    if (!isAllowedRequestOrigin(webReq)) {
      res.status(403).json({ error: "Cross-origin request blocked." });
      return null;
    }
    const session = await opts.resolveSession(req);
    const check = evaluateAdminAccess(session);
    if (!check.authorized || !check.session) {
      res.status(check.status).json({ error: check.reason });
      return null;
    }
    return check.session;
  };

  /** GET /api/providers */
  router.get("/api/providers", async (_req: Request, res: Response) => {
    const cacheKey = "providers:active";
    try {
      const hit = await cache.get(cacheKey);
      if (hit) {
        res.setHeader("X-Cache", "HIT");
        return res.type("application/json").send(hit);
      }
      const { rows } = await pool.query(
        `SELECT id, name, slug, logo_url AS "logoUrl", sort_order AS "sortOrder", is_featured AS "isFeatured"
         FROM providers
         WHERE is_active = TRUE
         ORDER BY sort_order ASC, id ASC`
      );
      const payload = JSON.stringify({ providers: rows });
      await cache.set(cacheKey, payload, 3600);
      return res.type("application/json").send(payload);
    } catch {
      return res.status(500).json({ error: "Failed to load platform providers." });
    }
  });

  /** GET /api/catalog (movie | tv | anime, cursor-paginated, primary provider join) */
  router.get("/api/catalog", async (req: Request, res: Response) => {
    try {
      const rawLimit = Number(req.query.limit ?? 24);
      const limit = Number.isFinite(rawLimit) ? Math.min(60, Math.max(1, Math.floor(rawLimit))) : 24;
      const sortKey = String(req.query.sort ?? "popular") as keyof typeof ALLOWED_SORT_MAP;
      const sortSpec = ALLOWED_SORT_MAP[sortKey] ?? ALLOWED_SORT_MAP.popular;

      const q = typeof req.query.q === "string" ? req.query.q.trim().slice(0, 120) : "";
      const type = typeof req.query.type === "string" ? req.query.type.trim().toLowerCase() : "";
      const genre = typeof req.query.genre === "string" ? req.query.genre.trim().toLowerCase().slice(0, 64) : "";
      const provider = typeof req.query.provider === "string" ? req.query.provider.trim().toLowerCase().slice(0, 64) : "";
      const yearNum = req.query.year ? Number(req.query.year) : NaN;
      const cursor = decodeCursor(typeof req.query.cursor === "string" ? req.query.cursor : undefined);

      const conditions: string[] = ["m.is_active = TRUE"];
      const params: unknown[] = [];

      if (q) {
        params.push(`%${q}%`);
        conditions.push(`m.title ILIKE $${params.length}`);
      }
      if (type === "movie" || type === "tv" || type === "anime") {
        params.push(type);
        conditions.push(`m.media_type = $${params.length}`);
      }
      if (Number.isFinite(yearNum) && yearNum >= 1888 && yearNum <= 2100) {
        params.push(Math.floor(yearNum));
        conditions.push(`m.release_year = $${params.length}`);
      }
      if (genre) {
        params.push(genre);
        conditions.push(
          `EXISTS (
            SELECT 1 FROM media_genres mg
            JOIN genres g ON g.id = mg.genre_id
            WHERE mg.media_item_id = m.id AND g.slug = $${params.length}
          )`
        );
      }
      if (provider) {
        params.push(provider);
        conditions.push(
          `(pp.slug = $${params.length} OR EXISTS (
            SELECT 1 FROM media_providers mp
            JOIN providers p ON p.id = mp.provider_id
            WHERE mp.media_item_id = m.id AND p.slug = $${params.length} AND p.is_active = TRUE
          ))`
        );
      }
      if (cursor) {
        params.push(cursor.v);
        const vIdx = params.length;
        params.push(cursor.id);
        const idIdx = params.length;
        conditions.push(`(${sortSpec.col}, m.id) < ($${vIdx}::${sortSpec.cast}, $${idIdx}::uuid)`);
      }

      params.push(limit + 1);
      const { rows } = await pool.query(
        `SELECT
           m.id,
           m.imdb_id AS "imdbId",
           m.tmdb_id AS "tmdbId",
           m.media_type AS "mediaType",
           m.is_anime_series AS "isAnimeSeries",
           m.title,
           m.overview,
           m.poster_url AS "posterUrl",
           m.backdrop_url AS "backdropUrl",
           m.release_year AS "releaseYear",
           m.rating,
           m.source_provider AS "sourceProvider",
           m.playback_type AS "playbackType",
           FALSE AS "supportsOfflineDownload",
           COALESCE(pp.name, 'Other / Unassigned') AS "primaryProviderName",
           COALESCE(pp.slug, 'other') AS "primaryProviderSlug",
           ${sortSpec.col} AS "_sort_val"
         FROM media_items m
         LEFT JOIN providers pp ON pp.id = m.primary_provider_id
         WHERE ${conditions.join(" AND ")}
         ORDER BY ${sortSpec.col} DESC, m.id DESC
         LIMIT $${params.length}`,
        params
      );

      const hasMore = rows.length > limit;
      const items = (hasMore ? rows.slice(0, limit) : rows).map(({ _sort_val, ...rest }) => rest);
      const lastRow = hasMore ? rows[limit - 1] : null;
      const nextCursor = lastRow ? encodeCursor(Number(lastRow._sort_val ?? 0), String(lastRow.id)) : null;

      return res.json({ items, nextCursor, hasMore });
    } catch {
      return res.status(500).json({ error: "Catalog query failed." });
    }
  });

  /** GET /api/live-tv — Pure vertical scroll (NO pagination), IN / NP / INTL + category + search */
  router.get("/api/live-tv", async (req: Request, res: Response) => {
    try {
      const country = typeof req.query.country === "string" ? req.query.country.trim().toUpperCase() : "";
      const category = typeof req.query.category === "string" ? req.query.category.trim() : "";
      const q = typeof req.query.q === "string" ? req.query.q.trim().slice(0, 120) : "";

      const conditions: string[] = ["is_active = TRUE"];
      const params: unknown[] = [];

      if (country === "IN" || country === "NP" || country === "INTL") {
        params.push(country);
        conditions.push(`country_code = $${params.length}`);
      }
      if (category && category.toLowerCase() !== "all") {
        params.push(category);
        conditions.push(`LOWER(category) = LOWER($${params.length})`);
      }
      if (q) {
        params.push(`%${q}%`);
        conditions.push(`name ILIKE $${params.length}`);
      }

      const { rows } = await pool.query(
        `SELECT id, name, slug, logo_url AS "logoUrl", stream_url AS "streamUrl",
                country_code AS "countryCode", category, is_active AS "isActive"
         FROM live_tv_channels
         WHERE ${conditions.join(" AND ")}
         ORDER BY sort_order ASC, name ASC`,
        params
      );
      return res.json({ channels: rows });
    } catch {
      return res.status(500).json({ error: "Failed to load live TV channels." });
    }
  });

  /** POST /api/resolve — vidsrc-only embed resolution for movie, tv, and anime */
  router.post("/api/resolve", async (req: Request, res: Response) => {
    const input = typeof req.body?.input === "string" ? req.body.input.trim() : "";
    const rawType = String(req.body?.mediaType || "movie").toLowerCase();
    const mediaType: MediaType = rawType === "tv" || rawType === "anime" ? rawType : "movie";
    const isAnimeSeries = Boolean(req.body?.isAnimeSeries);
    const season = Number.isInteger(req.body?.season) ? Number(req.body.season) : undefined;
    const episode = Number.isInteger(req.body?.episode) ? Number(req.body.episode) : undefined;

    if (!input) {
      return res.status(400).json({ error: "Provide an IMDb ID, TMDB ID, or valid vidsrc URL." });
    }
    try {
      const resolved = await resolver.resolve(input, {
        mediaType,
        isAnimeSeries,
        season,
        episode,
        authorizedForOffline: false
      });
      return res.json(resolved);
    } catch (err) {
      if (err instanceof StreamResolutionError) {
        const status = err.code === "METADATA_NOT_FOUND" ? 404 : err.code === "UNTRUSTED_DOMAIN" || err.code === "UNSAFE_URL" ? 403 : 400;
        return res.status(status).json({ error: err.message, code: err.code });
      }
      return res.status(502).json({ error: "Unable to resolve stream source." });
    }
  });

  /** POST /api/admin/overrides/primary-provider — Manual primary_provider_id override */
  router.post("/api/admin/overrides/primary-provider", async (req: Request, res: Response) => {
    const session = await ensureAdmin(req, res);
    if (!session) return;

    const mediaItemId = String(req.body?.mediaItemId || "").trim();
    const providerId = Number(req.body?.providerId);
    if (!/^[0-9a-f-]{36}$/i.test(mediaItemId) || !Number.isInteger(providerId) || providerId <= 0) {
      return res.status(400).json({ error: "Valid mediaItemId (UUID) and providerId are required." });
    }

    try {
      await pool.query(
        `UPDATE media_items SET primary_provider_id = $1, updated_at = NOW() WHERE id = $2::uuid`,
        [providerId, mediaItemId]
      );
      await pool.query(
        `INSERT INTO media_providers (media_item_id, provider_id, is_primary, region)
         VALUES ($1::uuid, $2, TRUE, 'IN')
         ON CONFLICT (media_item_id, provider_id, region) DO UPDATE SET is_primary = TRUE`,
        [mediaItemId, providerId]
      );
      await pool.query(
        `INSERT INTO admin_audit_logs (actor_email, action, target_type, target_id, details)
         VALUES ($1, 'override_primary_provider', 'media_item', $2, $3::jsonb)`,
        [session.email.toLowerCase(), mediaItemId, JSON.stringify({ providerId })]
      );
      return res.json({ ok: true, mediaItemId, providerId });
    } catch {
      return res.status(500).json({ error: "Failed to update primary provider." });
    }
  });

  /** POST /api/admin/m3u8 — Preview or commit M3U8 playlist import */
  router.post("/api/admin/m3u8", async (req: Request, res: Response) => {
    const session = await ensureAdmin(req, res);
    if (!session) return;

    const playlistText = typeof req.body?.playlistText === "string" ? req.body.playlistText : "";
    const commit = Boolean(req.body?.commit);
    if (!playlistText || playlistText.length > 2_000_000) {
      return res.status(400).json({ error: "Provide valid M3U8 playlist text (max 2MB)." });
    }

    const parsed = parseM3U8Playlist(playlistText);
    if (!commit) {
      return res.json({
        preview: true,
        validCount: parsed.channels.length,
        rejectedCount: parsed.rejected.length,
        channels: parsed.channels.slice(0, 100),
        rejected: parsed.rejected.slice(0, 50)
      });
    }

    try {
      let upserted = 0;
      for (const ch of parsed.channels) {
        await pool.query(
          `INSERT INTO live_tv_channels (name, slug, logo_url, stream_url, country_code, category, is_active)
           VALUES ($1, $2, $3, $4, $5, $6, TRUE)
           ON CONFLICT (slug) DO UPDATE SET
             name = EXCLUDED.name,
             logo_url = EXCLUDED.logo_url,
             stream_url = EXCLUDED.stream_url,
             country_code = EXCLUDED.country_code,
             category = EXCLUDED.category,
             is_active = TRUE,
             updated_at = NOW()`,
          [ch.name, ch.slug, ch.logo_url, ch.stream_url, ch.country_code, ch.category]
        );
        upserted++;
      }
      await pool.query(
        `INSERT INTO admin_audit_logs (actor_email, action, target_type, target_id, details)
         VALUES ($1, 'import_m3u8', 'live_tv_channels', 'batch', $2::jsonb)`,
        [session.email.toLowerCase(), JSON.stringify({ upserted, rejected: parsed.rejected.length })]
      );
      return res.json({ preview: false, upserted, rejectedCount: parsed.rejected.length });
    } catch {
      return res.status(500).json({ error: "M3U8 import failed." });
    }
  });

  /** GET /api/admin/audits/sources — Identify missing IMDb/TMDB fallbacks or unassigned primary providers */
  router.get("/api/admin/audits/sources", async (req: Request, res: Response) => {
    const session = await ensureAdmin(req, res);
    if (!session) return;
    try {
      const { rows } = await pool.query(
        `SELECT id, title, media_type AS "mediaType", imdb_id AS "imdbId", tmdb_id AS "tmdbId",
                primary_provider_id AS "primaryProviderId"
         FROM media_items
         WHERE is_active = TRUE AND (imdb_id IS NULL OR tmdb_id IS NULL OR primary_provider_id IS NULL)
         ORDER BY popularity_score DESC
         LIMIT 100`
      );
      return res.json({ items: rows });
    } catch {
      return res.status(500).json({ error: "Source audit query failed." });
    }
  });

  return router;
}
