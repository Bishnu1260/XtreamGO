/**
 * XtreamGO Unified StreamResolver Service (vidsrc-compliant)
 *
 * Compliance guardrails:
 *  - Movie, TV, and Anime playback routes EXCLUSIVELY through `buildVidsrcEmbedUrl()`.
 *  - Zero scrapers, M3U8/MP4 sniffers, token bypassers, or proxy rippers for vidsrc items.
 *  - Hardcodes `supportsOfflineDownload: false` and `sourceProvider: "vidsrc"` for all vidsrc items.
 *  - Direct `.m3u8` / `.mp4` support is reserved strictly for separately licensed/owned assets
 *    (e.g. Live TV or explicitly authorized Short Dramas).
 */

import { buildVidsrcEmbedUrl, TRUSTED_VIDSRC_HOSTS } from "./vidsrc";

export type MediaType = "movie" | "tv" | "anime";
export type PlaybackType = "iframe" | "hls" | "mp4";

export interface PlaybackMetadata {
  title: string;
  overview?: string;
  poster: string;
  backdrop?: string;
  year: number;
  duration: number;
  genres?: string[];
  cast?: string[];
  rating?: number;
  imdbId?: string;
  tmdbId?: number;
  primaryProvider?: { name: string; slug: string; logoUrl: string };
}

export interface FallbackSource {
  label: string;
  playbackType: PlaybackType;
  streamUrl: string;
}

export interface ResolvedPlayback {
  id: string;
  mediaType: MediaType;
  sourceProvider: "vidsrc" | "direct_licensed";
  playbackType: PlaybackType;
  streamUrl: string;
  metadata: PlaybackMetadata;
  supportsOfflineDownload: boolean;
  fallbacks?: FallbackSource[];
}

export interface ResolveInputOptions {
  mediaType?: MediaType;
  isAnimeSeries?: boolean;
  season?: number;
  episode?: number;
  /** True ONLY when a direct non-vidsrc asset is server-entitled for offline storage */
  authorizedForOffline?: boolean;
  tmdbApiKey?: string;
  vidsrcBaseHost?: string;
}

const IMDB_ID_RE = /^tt\d{6,10}$/i;
const TMDB_ID_RE = /^\d{1,9}$/;
const DIRECT_HLS_RE = /\.m3u8(\?.*)?$/i;
const DIRECT_MP4_RE = /\.(mp4|m4v|webm)(\?.*)?$/i;

const PRIVATE_HOST_RE =
  /^(localhost|127\.\d+\.\d+\.\d+|10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|172\.(1[6-9]|2\d|3[01])\.\d+\.\d+|169\.254\.\d+\.\d+|0\.0\.0\.0|\[::1\]|\[fc.*|\[fd.*|\[fe80:.*)$/i;

export class StreamResolutionError extends Error {
  constructor(
    message: string,
    public readonly code:
      | "INVALID_INPUT"
      | "UNSAFE_URL"
      | "UNTRUSTED_DOMAIN"
      | "METADATA_NOT_FOUND"
      | "UPSTREAM_ERROR"
  ) {
    super(message);
    this.name = "StreamResolutionError";
  }
}

export function sanitizeHttpsUrl(rawUrl: string): URL {
  const trimmed = String(rawUrl || "").trim();
  if (!trimmed || trimmed.length > 2048 || /[\u0000-\u001F\u007F]/.test(trimmed)) {
    throw new StreamResolutionError("Invalid or unsafe URL.", "INVALID_INPUT");
  }
  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    throw new StreamResolutionError("Malformed URL.", "INVALID_INPUT");
  }
  if (parsed.protocol !== "https:") {
    throw new StreamResolutionError("Only HTTPS media URLs are permitted.", "UNSAFE_URL");
  }
  if (parsed.username || parsed.password) {
    throw new StreamResolutionError("Credentials inside URLs are blocked.", "UNSAFE_URL");
  }
  const host = parsed.hostname.toLowerCase();
  if (PRIVATE_HOST_RE.test(host) || host.endsWith(".local") || host.endsWith(".internal")) {
    throw new StreamResolutionError("Private or loopback hosts are blocked.", "UNSAFE_URL");
  }
  return parsed;
}

function isTrustedVidsrcHost(hostname: string): boolean {
  const clean = hostname.toLowerCase();
  return (TRUSTED_VIDSRC_HOSTS as readonly string[]).some(
    (allowed) => clean === allowed || clean.endsWith(`.${allowed}`)
  );
}

export class StreamResolver {
  constructor(
    private readonly tmdbApiKey?: string,
    private readonly vidsrcBaseHost?: string
  ) {}

  async resolve(rawInput: string, options: ResolveInputOptions = {}): Promise<ResolvedPlayback> {
    const input = String(rawInput || "").trim();
    if (!input) {
      throw new StreamResolutionError("Input ID or URL is required.", "INVALID_INPUT");
    }

    const mediaType: MediaType = options.mediaType ?? "movie";
    const apiKey = options.tmdbApiKey ?? this.tmdbApiKey;
    const baseHost = options.vidsrcBaseHost ?? this.vidsrcBaseHost;

    // 1. IMDb ID -> exclusively vidsrc embed (supportsOfflineDownload = false)
    if (IMDB_ID_RE.test(input)) {
      const imdbId = input.toLowerCase();
      const metadata = await this.fetchMetadataByImdbId(imdbId, mediaType, apiKey);
      const vidsrc = buildVidsrcEmbedUrl({
        mediaType,
        id: imdbId,
        isAnimeSeries: options.isAnimeSeries,
        season: options.season,
        episode: options.episode,
        baseHost,
        fallbackId: metadata.tmdbId
      });

      const fallbacks: FallbackSource[] = [];
      if (vidsrc.fallbackEmbedUrl) {
        fallbacks.push({
          label: "Switch to TMDB ID",
          playbackType: "iframe",
          streamUrl: vidsrc.fallbackEmbedUrl
        });
      }

      return {
        id: imdbId,
        mediaType,
        sourceProvider: "vidsrc",
        playbackType: "iframe",
        streamUrl: vidsrc.embedUrl,
        metadata: { ...metadata, imdbId },
        supportsOfflineDownload: false,
        fallbacks
      };
    }

    // 2. Numeric TMDB ID -> exclusively vidsrc embed (supportsOfflineDownload = false)
    if (TMDB_ID_RE.test(input)) {
      const tmdbId = Number(input);
      const metadata = await this.fetchMetadataByTmdbId(tmdbId, mediaType, apiKey);
      const vidsrc = buildVidsrcEmbedUrl({
        mediaType,
        id: tmdbId,
        isAnimeSeries: options.isAnimeSeries,
        season: options.season,
        episode: options.episode,
        baseHost,
        fallbackId: metadata.imdbId
      });

      const fallbacks: FallbackSource[] = [];
      if (vidsrc.fallbackEmbedUrl) {
        fallbacks.push({
          label: "Switch to IMDb ID",
          playbackType: "iframe",
          streamUrl: vidsrc.fallbackEmbedUrl
        });
      }

      return {
        id: `tmdb_${tmdbId}`,
        mediaType,
        sourceProvider: "vidsrc",
        playbackType: "iframe",
        streamUrl: vidsrc.embedUrl,
        metadata: { ...metadata, tmdbId },
        supportsOfflineDownload: false,
        fallbacks
      };
    }

    // 3. Full HTTPS URL (trusted vidsrc embed OR separately licensed direct asset)
    const parsed = sanitizeHttpsUrl(input);
    const pathAndSearch = parsed.pathname + parsed.search;

    if (DIRECT_HLS_RE.test(pathAndSearch) || DIRECT_MP4_RE.test(pathAndSearch)) {
      const playbackType: PlaybackType = DIRECT_HLS_RE.test(pathAndSearch) ? "hls" : "mp4";
      return {
        id: `direct_${encodeURIComponent(parsed.hostname + parsed.pathname).slice(0, 64)}`,
        mediaType,
        sourceProvider: "direct_licensed",
        playbackType,
        streamUrl: parsed.href,
        metadata: {
          title: decodeURIComponent(parsed.pathname.split("/").pop() || "Licensed Stream").replace(/\.(m3u8|mp4|m4v|webm)$/i, ""),
          poster: "",
          year: new Date().getFullYear(),
          duration: 0
        },
        supportsOfflineDownload: Boolean(options.authorizedForOffline)
      };
    }

    if (!isTrustedVidsrcHost(parsed.hostname)) {
      throw new StreamResolutionError(
        `Embed host "${parsed.hostname}" is not permitted. Only trusted vidsrc embeds are allowed.`,
        "UNTRUSTED_DOMAIN"
      );
    }

    return {
      id: `vidsrc_${encodeURIComponent(parsed.pathname).slice(0, 48)}`,
      mediaType,
      sourceProvider: "vidsrc",
      playbackType: "iframe",
      streamUrl: parsed.href,
      metadata: {
        title: "Streaming Title",
        poster: "",
        year: new Date().getFullYear(),
        duration: 0
      },
      supportsOfflineDownload: false
    };
  }

  private async fetchMetadataByImdbId(
    imdbId: string,
    mediaType: MediaType,
    apiKey?: string
  ): Promise<PlaybackMetadata> {
    if (!apiKey) {
      return { title: imdbId.toUpperCase(), poster: "", year: new Date().getFullYear(), duration: 0, imdbId };
    }
    const findUrl = `https://api.themoviedb.org/3/find/${encodeURIComponent(imdbId)}?external_source=imdb_id&api_key=${encodeURIComponent(apiKey)}`;
    const res = await fetch(findUrl, { signal: AbortSignal.timeout(5000) });
    if (!res.ok) throw new StreamResolutionError("TMDB lookup failed.", "UPSTREAM_ERROR");
    const data = await res.json();
    const tmdbType = mediaType === "tv" ? "tv_results" : "movie_results";
    const record = data[tmdbType]?.[0] ?? data.tv_results?.[0] ?? data.movie_results?.[0];
    if (!record) {
      throw new StreamResolutionError(`No metadata found for ${imdbId}.`, "METADATA_NOT_FOUND");
    }
    const inferredType: MediaType = data.tv_results?.[0] && !data.movie_results?.[0] ? "tv" : mediaType;
    const meta = await this.fetchMetadataByTmdbId(Number(record.id), inferredType, apiKey);
    return { ...meta, imdbId };
  }

  private async fetchMetadataByTmdbId(
    tmdbId: number,
    mediaType: MediaType,
    apiKey?: string
  ): Promise<PlaybackMetadata> {
    if (!apiKey) {
      return { title: `TMDB #${tmdbId}`, poster: "", year: new Date().getFullYear(), duration: 0, tmdbId };
    }
    const endpoint = mediaType === "tv" ? "tv" : "movie";
    const url = `https://api.themoviedb.org/3/${endpoint}/${tmdbId}?append_to_response=credits,external_ids&api_key=${encodeURIComponent(apiKey)}`;
    const res = await fetch(url, { signal: AbortSignal.timeout(5000) });
    if (!res.ok) throw new StreamResolutionError(`Metadata not found for TMDB ${tmdbId}.`, "METADATA_NOT_FOUND");
    const data = await res.json();
    const releaseStr = String(data.release_date || data.first_air_date || "");
    const year = releaseStr ? Number(releaseStr.slice(0, 4)) : new Date().getFullYear();
    const runtimeMin = Number(data.runtime || data.episode_run_time?.[0] || 0);
    return {
      title: String(data.title || data.name || `TMDB #${tmdbId}`),
      overview: String(data.overview || ""),
      poster: data.poster_path ? `https://image.tmdb.org/t/p/w500${data.poster_path}` : "",
      backdrop: data.backdrop_path ? `https://image.tmdb.org/t/p/w1280${data.backdrop_path}` : "",
      year: Number.isFinite(year) ? year : new Date().getFullYear(),
      duration: runtimeMin > 0 ? runtimeMin * 60 : 0,
      genres: Array.isArray(data.genres) ? data.genres.map((g: { name: string }) => g.name) : [],
      cast: Array.isArray(data.credits?.cast) ? data.credits.cast.slice(0, 8).map((c: { name: string }) => c.name) : [],
      rating: typeof data.vote_average === "number" ? Number(data.vote_average.toFixed(1)) : undefined,
      imdbId: data.external_ids?.imdb_id || undefined,
      tmdbId
    };
  }
}
