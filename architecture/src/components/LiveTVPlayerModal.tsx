import React, { useEffect, useRef, useState } from "react";
import Hls from "hls.js";
import type { LiveChannelItem } from "./LiveTVTab";

export interface LiveTVPlayerModalProps {
  channel: LiveChannelItem;
  channels: LiveChannelItem[];
  onSelectChannel: (channel: LiveChannelItem) => void;
  onClose: () => void;
}

function isSafeStreamUrl(raw: string): boolean {
  try {
    const u = new URL(raw);
    return u.protocol === "https:" || u.protocol === "http:";
  } catch {
    return false;
  }
}

/**
 * Live TV Player Modal using hls.js where required with native <video> fallback
 * and instant quick channel switching.
 */
export const LiveTVPlayerModal: React.FC<LiveTVPlayerModalProps> = ({
  channel,
  channels,
  onSelectChannel,
  onClose
}) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const hlsRef = useRef<Hls | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [retryKey, setRetryKey] = useState(0);

  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;

    setErrorMsg(null);
    if (hlsRef.current) {
      hlsRef.current.destroy();
      hlsRef.current = null;
    }

    if (!isSafeStreamUrl(channel.streamUrl)) {
      setErrorMsg("Invalid broadcast stream URL.");
      return;
    }

    if (Hls.isSupported() && /\.m3u8(\?.*)?$/i.test(channel.streamUrl)) {
      const hls = new Hls({ maxBufferLength: 24, liveSyncDurationCount: 3 });
      hlsRef.current = hls;
      hls.loadSource(channel.streamUrl);
      hls.attachMedia(video);
      hls.on(Hls.Events.MANIFEST_PARSED, () => {
        video.play().catch(() => {});
      });
      hls.on(Hls.Events.ERROR, (_e, data) => {
        if (data.fatal) {
          setErrorMsg("Stream unavailable right now. Retry or switch channel.");
        }
      });
    } else if (video.canPlayType("application/vnd.apple.mpegurl") || !/\.m3u8/i.test(channel.streamUrl)) {
      video.src = channel.streamUrl;
      video.play().catch(() => {});
      video.onerror = () => setErrorMsg("Unable to play broadcast stream.");
    } else {
      setErrorMsg("HLS playback is not supported in this browser.");
    }

    return () => {
      if (hlsRef.current) {
        hlsRef.current.destroy();
        hlsRef.current = null;
      }
    };
  }, [channel.streamUrl, retryKey]);

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 p-3 backdrop-blur-sm sm:p-6"
      role="dialog"
      aria-modal="true"
      aria-label={`Live TV player: ${channel.name}`}
    >
      <div className="w-full max-w-4xl overflow-hidden rounded-2xl border border-white/10 bg-[#09090b] shadow-2xl">
        <div className="flex items-center justify-between gap-3 border-b border-white/10 px-4 py-3">
          <div className="flex min-w-0 items-center gap-2.5">
            <span className="h-2 w-2 shrink-0 rounded-full bg-red-500 shadow-[0_0_8px_#ef4444]" aria-hidden="true" />
            <h2 className="truncate text-sm font-extrabold uppercase text-white sm:text-base">{channel.name}</h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg border border-white/15 bg-zinc-900 px-3 py-1.5 text-xs font-semibold text-zinc-200 hover:border-white/30"
          >
            Close
          </button>
        </div>

        <div className="relative aspect-video w-full bg-black">
          <video ref={videoRef} controls playsInline className="h-full w-full object-contain bg-black" />
          {errorMsg && (
            <div className="absolute inset-0 flex flex-col items-center justify-center bg-zinc-950/92 p-6 text-center">
              <p className="text-sm font-semibold text-red-400">{errorMsg}</p>
              <button
                type="button"
                onClick={() => setRetryKey((k) => k + 1)}
                className="mt-3 rounded-xl bg-[#00D2FF]/20 border border-[#00D2FF] px-4 py-2 text-xs font-bold text-[#00D2FF]"
              >
                Retry Channel
              </button>
            </div>
          )}
        </div>

        {/* Quick Channel Switcher */}
        <div className="border-t border-white/10 bg-zinc-950 p-3">
          <div className="flex gap-2 overflow-x-auto pb-1 scrollbar-none">
            {channels.map((ch) => {
              const active = ch.id === channel.id;
              return (
                <button
                  key={ch.id}
                  type="button"
                  onClick={() => onSelectChannel(ch)}
                  className={`shrink-0 rounded-xl border px-3 py-2 text-[11px] font-bold uppercase transition ${
                    active
                      ? "border-[#00D2FF] bg-[#00D2FF]/15 text-[#00D2FF] shadow-[0_0_12px_rgba(0,210,255,0.3)]"
                      : "border-white/10 bg-[#131924]/70 text-zinc-300 hover:border-white/25"
                  }`}
                >
                  {ch.name}
                </button>
              );
            })}
          </div>
        </div>
      </div>
    </div>
  );
};
