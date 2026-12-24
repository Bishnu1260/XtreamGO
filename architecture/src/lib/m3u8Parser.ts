/**
 * XtreamGO — Safe M3U8 Playlist Parser for Live TV Channels (IN / NP / INTL)
 *
 * Security & data hygiene:
 *  - Only accepts http:/https: playlist stream URLs ending with .m3u8 (or explicit HLS path).
 *  - Blocks javascript:, data:, file:, ftp:, embedded credentials, loopback, and private IP ranges.
 *  - Normalizes country_code ('IN' | 'NP' | 'INTL'), category, and deduplicates by slug.
 */

export type LiveCountryCode = "IN" | "NP" | "INTL";

export const LIVE_TV_CATEGORIES = [
  "Sports",
  "News",
  "Entertainment",
  "Movies",
  "Music",
  "Kids"
] as const;

export type LiveCategory = (typeof LIVE_TV_CATEGORIES)[number];

export interface ParsedLiveChannel {
  name: string;
  slug: string;
  logo_url: string;
  stream_url: string;
  country_code: LiveCountryCode;
  category: LiveCategory;
  is_active: true;
}

export interface RejectedPlaylistEntry {
  line: number;
  name: string;
  rawUrl: string;
  reason: string;
}

export interface M3U8ParseResult {
  channels: ParsedLiveChannel[];
  rejected: RejectedPlaylistEntry[];
}

const PRIVATE_OR_LOOPBACK_HOST_RE =
  /^(localhost|127\.\d+\.\d+\.\d+|10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|172\.(1[6-9]|2\d|3[01])\.\d+\.\d+|169\.254\.\d+\.\d+|0\.0\.0\.0|\[::1\]|\[fc.*|\[fd.*|\[fe80:.*)$/i;

const CONTROL_CHAR_RE = /[\u0000-\u001F\u007F]/;

export function slugifyChannelName(name: string): string {
  return name
    .toLowerCase()
    .normalize("NFKD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 120) || "channel";
}

function validateStreamOrLogoUrl(raw: string, requireM3u8: boolean): string | null {
  const trimmed = String(raw || "").trim();
  if (!trimmed || trimmed.length > 2048 || CONTROL_CHAR_RE.test(trimmed)) return null;
  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }
  if (parsed.protocol !== "https:" && parsed.protocol !== "http:") return null;
  if (parsed.username || parsed.password) return null;
  const host = parsed.hostname.toLowerCase();
  if (PRIVATE_OR_LOOPBACK_HOST_RE.test(host) || host.endsWith(".local") || host.endsWith(".internal")) {
    return null;
  }
  if (requireM3u8 && !/\.m3u8(\?.*)?$/i.test(parsed.pathname + parsed.search)) {
    return null;
  }
  return parsed.href;
}

function extractExtinfAttr(metaLine: string, attrName: string): string {
  const re = new RegExp(`${attrName}\\s*=\\s*"([^"]*)"`, "i");
  const match = metaLine.match(re);
  return match ? match[1].trim() : "";
}

function inferCountryCode(rawCountry: string, groupTitle: string, name: string): LiveCountryCode {
  const hay = `${rawCountry} ${groupTitle} ${name}`.toLowerCase();
  if (/\b(np|nepal|nepali|kantipur|ap1|image|sagarmatha|ntv|avenues|news24\s*nepal|himalaya)\b/i.test(hay)) {
    return "NP";
  }
  if (
    /\b(in|ind|india|indian|hindi|tamil|telugu|malayalam|kannada|bengali|marathi|punjabi|aaj\s*tak|ndtv|zee|sony|star|colors|dd\s*national|republic|abp)\b/i.test(
      hay
    )
  ) {
    return "IN";
  }
  return "INTL";
}

function normalizeCategory(groupTitle: string, name: string): LiveCategory {
  const hay = `${groupTitle} ${name}`.toLowerCase();
  if (/\b(sport|cricket|football|soccer|ten|star\s*sports|sony\s*sports|espn|ipl)\b/i.test(hay)) return "Sports";
  if (/\b(news|samachar|aaj\s*tak|ndtv|abp|republic|cnn|bbc|kantipur\s*news|sagarmatha)\b/i.test(hay)) return "News";
  if (/\b(movie|cinema|film|plex|goldmines|max|cine)\b/i.test(hay)) return "Movies";
  if (/\b(music|mtv|9xm|vh1|b4u\s*music|zing|mastiii|hits)\b/i.test(hay)) return "Music";
  if (/\b(kid|cartoon|nick|pogo|disney\s*junior|hungama|sonic|animax)\b/i.test(hay)) return "Kids";
  return "Entertainment";
}

/**
 * Parses raw M3U / M3U8 playlist text into validated `live_tv_channels` records.
 */
export function parseM3U8Playlist(playlistText: string): M3U8ParseResult {
  const lines = String(playlistText || "")
    .replace(/\r\n/g, "\n")
    .replace(/\r/g, "\n")
    .split("\n");

  const channels: ParsedLiveChannel[] = [];
  const rejected: RejectedPlaylistEntry[] = [];
  const seenSlugs = new Set<string>();

  let pendingMeta: {
    name: string;
    logoUrl: string;
    groupTitle: string;
    rawCountry: string;
    line: number;
  } | null = null;

  for (let i = 0; i < lines.length; i++) {
    const line = lines[i].trim();
    if (!line || line === "#EXTM3U") continue;

    if (line.startsWith("#EXTINF")) {
      const commaIdx = line.lastIndexOf(",");
      const displayName = (commaIdx >= 0 ? line.slice(commaIdx + 1) : extractExtinfAttr(line, "tvg-name")).trim();
      const rawLogo = extractExtinfAttr(line, "tvg-logo");
      const safeLogo = validateStreamOrLogoUrl(rawLogo, false) || "";
      pendingMeta = {
        name: displayName.slice(0, 180) || `Channel ${i + 1}`,
        logoUrl: safeLogo,
        groupTitle: extractExtinfAttr(line, "group-title"),
        rawCountry: extractExtinfAttr(line, "tvg-country"),
        line: i + 1
      };
      continue;
    }

    if (line.startsWith("#")) continue;

    // Stream URL line
    const meta = pendingMeta ?? {
      name: `Channel ${channels.length + 1}`,
      logoUrl: "",
      groupTitle: "",
      rawCountry: "",
      line: i + 1
    };
    pendingMeta = null;

    const validUrl = validateStreamOrLogoUrl(line, true);
    if (!validUrl) {
      rejected.push({
        line: i + 1,
        name: meta.name,
        rawUrl: line.slice(0, 240),
        reason: "Malformed, unsafe, private-host, or non-.m3u8 stream URL."
      });
      continue;
    }

    const baseSlug = slugifyChannelName(meta.name);
    let uniqueSlug = baseSlug;
    let suffix = 2;
    while (seenSlugs.has(uniqueSlug)) {
      uniqueSlug = `${baseSlug}-${suffix++}`;
    }
    seenSlugs.add(uniqueSlug);

    channels.push({
      name: meta.name,
      slug: uniqueSlug,
      logo_url: meta.logoUrl,
      stream_url: validUrl,
      country_code: inferCountryCode(meta.rawCountry, meta.groupTitle, meta.name),
      category: normalizeCategory(meta.groupTitle, meta.name),
      is_active: true
    });
  }

  return { channels, rejected };
}
