/**
 * XtreamGO — Canonical vidsrc Embed URL Builder
 *
 * Compliance guarantees:
 *  - Routes ALL movie, tv, and anime playback exclusively through vidsrc iframe embeds.
 *  - No scraping, no M3U8/MP4 sniffing, no token bypassing, no proxy ripping.
 *  - Hardcodes playbackType = "iframe", sourceProvider = "vidsrc", supportsOfflineDownload = false.
 */

export type VidsrcMediaType = "movie" | "tv" | "anime";

export interface VidsrcEmbedRequest {
  mediaType: VidsrcMediaType;
  /** IMDb ID (e.g. "tt1300854") or numeric TMDB ID (e.g. "68721" or 68721) */
  id: string | number;
  /** For episodic TV / anime series */
  season?: number;
  episode?: number;
  /** True when an anime entry is a series rather than a standalone anime movie */
  isAnimeSeries?: boolean;
  /** Optional trusted vidsrc host override from process.env.VIDSRC_BASE_HOST */
  baseHost?: string;
  /** Optional alternate ID (e.g. TMDB ID when primary is IMDb ID, or vice versa) */
  fallbackId?: string | number | null;
}

export interface VidsrcEmbedResult {
  embedUrl: string;
  fallbackEmbedUrl: string | null;
  sourceProvider: "vidsrc";
  playbackType: "iframe";
  supportsOfflineDownload: false;
  idType: "imdb" | "tmdb";
  normalizedMediaType: "movie" | "tv";
  canonicalId: string;
}

export const TRUSTED_VIDSRC_HOSTS = [
  "vidsrc.sh",
  "vidsrc.to",
  "vidsrc.me",
  "vidsrc.cc",
  "vidsrc.xyz"
] as const;

const IMDB_ID_RE = /^tt\d{6,10}$/i;
const TMDB_ID_RE = /^\d{1,9}$/;

export function classifyMediaId(rawId: string | number): { idType: "imdb" | "tmdb"; value: string } {
  const clean = String(rawId ?? "").trim();
  if (IMDB_ID_RE.test(clean)) {
    return { idType: "imdb", value: clean.toLowerCase() };
  }
  if (TMDB_ID_RE.test(clean) && Number(clean) > 0) {
    return { idType: "tmdb", value: String(Number(clean)) };
  }
  throw new Error(`Invalid media ID "${clean}". Expected IMDb ID (tt...) or positive numeric TMDB ID.`);
}

export function resolveTrustedVidsrcHost(requestedHost?: string): string {
  const fallback = TRUSTED_VIDSRC_HOSTS[0];
  const candidate = String(requestedHost || fallback)
    .trim()
    .toLowerCase()
    .replace(/^https?:\/\//, "")
    .replace(/\/.*$/, "");
  return (TRUSTED_VIDSRC_HOSTS as readonly string[]).includes(candidate) ? candidate : fallback;
}

function formatVidsrcUrl(
  host: string,
  routeType: "movie" | "tv",
  canonicalId: string,
  season?: number,
  episode?: number
): string {
  const safeId = encodeURIComponent(canonicalId);
  if (routeType === "tv") {
    const hasSeason = Number.isInteger(season) && (season as number) >= 1;
    const hasEpisode = Number.isInteger(episode) && (episode as number) >= 1;
    if (hasSeason && hasEpisode) {
      return `https://${host}/embed/tv/${safeId}/${season}/${episode}`;
    }
    return `https://${host}/embed/tv/${safeId}`;
  }
  return `https://${host}/embed/movie/${safeId}`;
}

/**
 * Dynamically builds a validated, streaming-only vidsrc embed URL.
 * Always sets `supportsOfflineDownload: false` and `sourceProvider: "vidsrc"`.
 */
export function buildVidsrcEmbedUrl(input: VidsrcEmbedRequest): VidsrcEmbedResult {
  const { idType, value } = classifyMediaId(input.id);
  const host = resolveTrustedVidsrcHost(input.baseHost);

  const isEpisodic =
    input.mediaType === "tv" ||
    (input.mediaType === "anime" &&
      (Boolean(input.isAnimeSeries) ||
        (Number.isInteger(input.season) && (input.season as number) >= 1) ||
        (Number.isInteger(input.episode) && (input.episode as number) >= 1)));

  const normalizedMediaType: "movie" | "tv" = isEpisodic ? "tv" : "movie";
  const season = isEpisodic && Number.isInteger(input.season) && (input.season as number) >= 1 ? input.season : undefined;
  const episode = isEpisodic && Number.isInteger(input.episode) && (input.episode as number) >= 1 ? input.episode : undefined;

  const embedUrl = formatVidsrcUrl(host, normalizedMediaType, value, season, episode);

  let fallbackEmbedUrl: string | null = null;
  if (input.fallbackId !== undefined && input.fallbackId !== null && String(input.fallbackId).trim() !== "") {
    try {
      const alt = classifyMediaId(input.fallbackId);
      if (alt.value !== value) {
        fallbackEmbedUrl = formatVidsrcUrl(host, normalizedMediaType, alt.value, season, episode);
      }
    } catch {
      fallbackEmbedUrl = null;
    }
  }

  return {
    embedUrl,
    fallbackEmbedUrl,
    sourceProvider: "vidsrc",
    playbackType: "iframe",
    supportsOfflineDownload: false,
    idType,
    normalizedMediaType,
    canonicalId: value
  };
}
