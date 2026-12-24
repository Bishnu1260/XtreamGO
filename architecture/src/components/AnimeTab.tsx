import React, { useMemo, useState } from "react";
import { buildVidsrcEmbedUrl } from "../lib/vidsrc";
import type { ResolvedPlayback } from "../lib/streamResolver";
import { XtreamPlayer } from "./XtreamPlayer";

export interface AnimeCatalogItem {
  id: string;
  title: string;
  imdbId?: string | null;
  tmdbId?: number | null;
  isAnimeSeries: boolean;
  posterUrl: string;
  releaseYear: number;
  rating?: number;
  primaryProviderName?: string;
  primaryProviderSlug?: string;
  seasons?: Array<{ seasonNumber: number; episodeCount: number }>;
}

export interface AnimeTabProps {
  items: AnimeCatalogItem[];
  savedIds: Set<string>;
  onToggleMyList: (item: AnimeCatalogItem) => void;
}

/**
 * Dedicated Anime Tab supporting Anime Movies & episodic series via vidsrc.
 * Features season/episode selectors, reload/retry, IMDb/TMDB ID fallback,
 * "Source unavailable" states, and My List toggles.
 */
export const AnimeTab: React.FC<AnimeTabProps> = ({ items, savedIds, onToggleMyList }) => {
  const [selected, setSelected] = useState<AnimeCatalogItem | null>(items[0] ?? null);
  const [season, setSeason] = useState(1);
  const [episode, setEpisode] = useState(1);
  const [preferTmdb, setPreferTmdb] = useState(false);

  const seasons = selected?.seasons?.length ? selected.seasons : [{ seasonNumber: 1, episodeCount: 12 }];
  const currentSeasonMeta = seasons.find((s) => s.seasonNumber === season) ?? seasons[0];
  const episodeNumbers = useMemo(
    () => Array.from({ length: Math.min(currentSeasonMeta.episodeCount, 200) }, (_, i) => i + 1),
    [currentSeasonMeta.episodeCount]
  );

  const resolvedMedia = useMemo<ResolvedPlayback | null>(() => {
    if (!selected) return null;
    const primaryId = preferTmdb ? selected.tmdbId ?? selected.imdbId : selected.imdbId ?? selected.tmdbId;
    const alternateId = preferTmdb ? selected.imdbId : selected.tmdbId;
    if (!primaryId) return null;

    const vidsrc = buildVidsrcEmbedUrl({
      mediaType: "anime",
      id: primaryId,
      isAnimeSeries: selected.isAnimeSeries,
      season: selected.isAnimeSeries ? season : undefined,
      episode: selected.isAnimeSeries ? episode : undefined,
      fallbackId: alternateId
    });

    return {
      id: `${selected.id}-${season}-${episode}-${preferTmdb ? "tmdb" : "imdb"}`,
      mediaType: "anime",
      sourceProvider: "vidsrc",
      playbackType: "iframe",
      streamUrl: vidsrc.embedUrl,
      supportsOfflineDownload: false,
      metadata: {
        title: selected.isAnimeSeries ? `${selected.title} — S${season} E${episode}` : selected.title,
        poster: selected.posterUrl,
        year: selected.releaseYear,
        duration: 0,
        rating: selected.rating,
        imdbId: selected.imdbId ?? undefined,
        tmdbId: selected.tmdbId ?? undefined,
        primaryProvider: selected.primaryProviderName
          ? { name: selected.primaryProviderName, slug: selected.primaryProviderSlug || "other", logoUrl: "" }
          : undefined
      },
      fallbacks: vidsrc.fallbackEmbedUrl
        ? [
            {
              label: preferTmdb ? "Switch to IMDb ID" : "Switch to TMDB ID",
              playbackType: "iframe",
              streamUrl: vidsrc.fallbackEmbedUrl
            }
          ]
        : []
    };
  }, [selected, season, episode, preferTmdb]);

  return (
    <section className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <span className="h-5 w-1 rounded-full bg-red-500" aria-hidden="true" />
          <h1 className="text-xl font-extrabold text-white">Anime</h1>
        </div>
        {selected && (
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => setPreferTmdb((v) => !v)}
              className="rounded-lg border border-zinc-700 bg-zinc-900 px-3 py-1.5 text-xs font-semibold text-zinc-200 hover:border-zinc-500"
            >
              ID Mode: {preferTmdb ? "TMDB" : "IMDb"}
            </button>
            <button
              type="button"
              onClick={() => onToggleMyList(selected)}
              className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
                savedIds.has(selected.id)
                  ? "bg-red-600 text-white"
                  : "border border-zinc-700 bg-zinc-900 text-zinc-200 hover:border-zinc-500"
              }`}
            >
              {savedIds.has(selected.id) ? "In My List" : "+ My List"}
            </button>
          </div>
        )}
      </div>

      {selected && resolvedMedia ? (
        <div className="space-y-4">
          <XtreamPlayer media={resolvedMedia} />

          {selected.isAnimeSeries && (
            <div className="flex flex-wrap items-center gap-3 rounded-2xl border border-white/10 bg-[#131924]/60 p-3">
              <label className="text-xs font-semibold text-zinc-300">
                Season
                <select
                  value={season}
                  onChange={(e) => {
                    setSeason(Number(e.target.value));
                    setEpisode(1);
                  }}
                  className="ml-2 rounded-lg border border-zinc-700 bg-zinc-900 px-2.5 py-1.5 text-xs text-white"
                >
                  {seasons.map((s) => (
                    <option key={s.seasonNumber} value={s.seasonNumber}>
                      Season {s.seasonNumber}
                    </option>
                  ))}
                </select>
              </label>

              <div className="flex flex-wrap gap-1.5">
                {episodeNumbers.map((epNum) => (
                  <button
                    key={epNum}
                    type="button"
                    onClick={() => setEpisode(epNum)}
                    className={`min-w-[38px] rounded-lg px-2.5 py-1.5 text-xs font-bold transition ${
                      episode === epNum
                        ? "bg-red-600 text-white"
                        : "border border-zinc-700 bg-zinc-900 text-zinc-300 hover:border-zinc-500"
                    }`}
                  >
                    E{epNum}
                  </button>
                ))}
              </div>
            </div>
          )}
        </div>
      ) : (
        <div className="rounded-2xl border border-white/10 bg-zinc-900/60 p-8 text-center">
          <p className="text-sm font-semibold text-red-400">Source unavailable</p>
          <p className="mt-1 text-xs text-zinc-400">Select an anime title below with a valid IMDb or TMDB ID.</p>
        </div>
      )}

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
        {items.map((item) => {
          const isActive = selected?.id === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => {
                setSelected(item);
                setSeason(1);
                setEpisode(1);
              }}
              className={`group overflow-hidden rounded-xl border text-left transition ${
                isActive ? "border-red-500 bg-zinc-900 shadow-[0_0_20px_rgba(239,68,68,0.28)]" : "border-white/10 bg-zinc-900/60 hover:border-white/25"
              }`}
            >
              <div className="aspect-[2/3] w-full overflow-hidden bg-zinc-950">
                <img src={item.posterUrl} alt={item.title} loading="lazy" className="h-full w-full object-cover transition group-hover:scale-105" />
              </div>
              <div className="p-2.5">
                <p className="truncate text-xs font-bold text-white">{item.title}</p>
                <p className="mt-0.5 text-[11px] text-zinc-400">
                  {item.releaseYear} &bull; {item.isAnimeSeries ? "Series" : "Movie"}
                </p>
              </div>
            </button>
          );
        })}
      </div>
    </section>
  );
};
