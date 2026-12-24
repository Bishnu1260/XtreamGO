import React, { useMemo, useState } from "react";
import type { FallbackSource, ResolvedPlayback } from "../lib/streamResolver";

export interface XtreamPlayerProps {
  media: ResolvedPlayback;
}

function isSafeHttpsUrl(raw: string): boolean {
  try {
    return new URL(raw).protocol === "https:";
  } catch {
    return false;
  }
}

/**
 * Simple, uncluttered <XtreamPlayer /> using the canonical vidsrc.sh iframe embed.
 * Zero API key required — just pass an IMDb (tt…) or numeric TMDB ID.
 */
export const XtreamPlayer: React.FC<XtreamPlayerProps> = ({ media }) => {
  const [activeIndex, setActiveIndex] = useState(0);

  const sources = useMemo<FallbackSource[]>(() => {
    const primary: FallbackSource = {
      label: "Primary",
      playbackType: "iframe",
      streamUrl: media.streamUrl
    };
    return [primary, ...(media.fallbacks ?? [])];
  }, [media]);

  const currentSource = sources[activeIndex] ?? sources[0];
  const isValidUrl = isSafeHttpsUrl(currentSource.streamUrl);

  return (
    <div className="w-full overflow-hidden rounded-xl border border-white/10 bg-black">
      <div className="flex items-center justify-between gap-2 px-4 py-2.5 bg-zinc-950 border-b border-white/10">
        <h2 className="truncate text-sm font-semibold text-white">{media.metadata.title}</h2>
        <div className="flex items-center gap-3 shrink-0 text-xs">
          {sources.length > 1 && (
            <button
              type="button"
              onClick={() => setActiveIndex((i) => (i + 1) % sources.length)}
              className="text-zinc-300 hover:text-white underline-offset-2 hover:underline"
            >
              Switch Source
            </button>
          )}
          <span className="text-zinc-400">Streaming only</span>
        </div>
      </div>

      {isValidUrl ? (
        <iframe
          key={currentSource.streamUrl}
          src={currentSource.streamUrl}
          title={media.metadata.title}
          width="100%"
          height={560}
          frameBorder={0}
          allowFullScreen
          sandbox="allow-scripts allow-same-origin allow-presentation"
          referrerPolicy="strict-origin-when-cross-origin"
          className="block w-full border-0 bg-black"
        />
      ) : (
        <div className="flex h-[560px] items-center justify-center bg-black text-sm text-zinc-400">
          Source unavailable
        </div>
      )}
    </div>
  );
};
