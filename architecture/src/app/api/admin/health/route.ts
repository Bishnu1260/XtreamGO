import { NextResponse } from "next/server";
import type { Pool } from "pg";
import { evaluateAdminAccess, type AuthenticatedSession } from "@/lib/adminGuard";

/**
 * GET /api/admin/health
 * Server-guarded diagnostic endpoint verifying database reachability,
 * provider integrity, live TV count, and items missing primary_provider_id.
 * Exposes zero secrets or connection strings.
 */
export async function handleAdminHealth(
  pool: Pool,
  session: AuthenticatedSession | null
): Promise<Response> {
  const access = evaluateAdminAccess(session);
  if (!access.authorized) {
    return NextResponse.json(
      { error: access.reason },
      { status: access.status, headers: { "Cache-Control": "no-store" } }
    );
  }

  const startedAt = Date.now();
  try {
    const [dbPing, mediaStats, liveStats, providerStats] = await Promise.all([
      pool.query("SELECT 1 AS ok"),
      pool.query(`
        SELECT
          COUNT(*)::int AS total_media,
          COUNT(*) FILTER (WHERE primary_provider_id IS NULL)::int AS missing_primary,
          COUNT(*) FILTER (WHERE imdb_id IS NULL AND tmdb_id IS NULL)::int AS missing_ids
        FROM media_items
        WHERE is_active = TRUE
      `),
      pool.query(`
        SELECT COUNT(*)::int AS active_channels
        FROM live_tv_channels
        WHERE is_active = TRUE
      `),
      pool.query(`
        SELECT COUNT(*)::int AS active_providers
        FROM providers
        WHERE is_active = TRUE
      `)
    ]);

    return NextResponse.json(
      {
        status: dbPing.rows[0]?.ok === 1 ? "healthy" : "degraded",
        latencyMs: Date.now() - startedAt,
        checks: {
          database: "ok",
          providers: providerStats.rows[0]?.active_providers ?? 0,
          activeMedia: mediaStats.rows[0]?.total_media ?? 0,
          missingPrimaryProvider: mediaStats.rows[0]?.missing_primary ?? 0,
          missingImdbAndTmdb: mediaStats.rows[0]?.missing_ids ?? 0,
          activeLiveChannels: liveStats.rows[0]?.active_channels ?? 0
        },
        checkedAt: new Date().toISOString()
      },
      { headers: { "Cache-Control": "no-store" } }
    );
  } catch {
    return NextResponse.json(
      { status: "unhealthy", latencyMs: Date.now() - startedAt, error: "Diagnostic query failed." },
      { status: 503, headers: { "Cache-Control": "no-store" } }
    );
  }
}

export async function GET() {
  return NextResponse.json(
    {
      error:
        "Wire handleAdminHealth(pool, await getServerSession()) with your server PostgreSQL pool and verified session adapter."
    },
    { status: 501, headers: { "Cache-Control": "no-store" } }
  );
}
