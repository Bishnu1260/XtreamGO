import React, { useMemo, useState } from "react";
import { LiveTVPlayerModal } from "./LiveTVPlayerModal";

export interface LiveChannelItem {
  id: string;
  name: string;
  slug: string;
  logoUrl: string;
  streamUrl: string;
  countryCode: "IN" | "NP" | "INTL";
  category: string;
  isActive: boolean;
}

const FILTER_PILLS = [
  "All",
  "India",
  "Nepal",
  "Sports",
  "News",
  "Entertainment",
  "Movies",
  "Music",
  "Kids"
] as const;

export interface LiveTVTabProps {
  channels: LiveChannelItem[];
}

/**
 * Live TV Tab — Indian & Nepali M3U8 Channels
 * Strict layout constraints:
 *  - Minimal header ONLY: "Live TV Channels", glowing red "• LIVE" badge, pills, compact search.
 *  - Zero promotional/availability/channel-count copy.
 *  - Pure continuous vertical scroll (NO pagination, NO top slide strip).
 *  - Strictly 3 columns on mobile (grid-cols-3) and 4 columns on desktop/tablet/TV (lg:grid-cols-4).
 */
export const LiveTVTab: React.FC<LiveTVTabProps> = ({ channels }) => {
  const [activeFilter, setActiveFilter] = useState<(typeof FILTER_PILLS)[number]>("All");
  const [searchQuery, setSearchQuery] = useState("");
  const [activeChannel, setActiveChannel] = useState<LiveChannelItem | null>(null);

  const filteredChannels = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return channels.filter((ch) => {
      if (!ch.isActive) return false;
      if (q && !ch.name.toLowerCase().includes(q)) return false;
      if (activeFilter === "All") return true;
      if (activeFilter === "India") return ch.countryCode === "IN";
      if (activeFilter === "Nepal") return ch.countryCode === "NP";
      return ch.category.toLowerCase() === activeFilter.toLowerCase();
    });
  }, [channels, activeFilter, searchQuery]);

  return (
    <section className="space-y-4">
      {/* Minimal Header Only */}
      <div className="space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <h1 className="text-xl font-extrabold tracking-tight text-white">Live TV Channels</h1>
            <span className="inline-flex items-center gap-1.5 rounded-full border border-red-500/40 bg-red-500/15 px-2.5 py-0.5 text-[10px] font-extrabold uppercase tracking-wider text-red-400 shadow-[0_0_12px_rgba(239,68,68,0.45)]">
              <span className="h-1.5 w-1.5 rounded-full bg-red-500 shadow-[0_0_8px_#ef4444]" aria-hidden="true" />
              LIVE
            </span>
          </div>

          <input
            type="search"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Search channels..."
            aria-label="Search channels"
            className="w-full rounded-xl border border-white/10 bg-[#131924]/70 px-3 py-2 text-xs text-white placeholder-zinc-400 outline-none transition focus:border-[#00D2FF] sm:w-56"
          />
        </div>

        <div className="flex gap-2 overflow-x-auto pb-1 scrollbar-none">
          {FILTER_PILLS.map((pill) => {
            const isSelected = activeFilter === pill;
            return (
              <button
                key={pill}
                type="button"
                onClick={() => setActiveFilter(pill)}
                className={`shrink-0 rounded-full border px-3 py-1.5 text-xs font-semibold transition ${
                  isSelected
                    ? "border-[#00D2FF] bg-[#00D2FF]/15 text-[#00D2FF] shadow-[0_0_14px_rgba(0,210,255,0.28)]"
                    : "border-white/10 bg-[#131924]/60 text-zinc-300 hover:border-white/25 hover:text-white"
                }`}
              >
                {pill}
              </button>
            );
          })}
        </div>
      </div>

      {/* Pure Vertical Scroll — Strictly 3 Columns Mobile / 4 Columns Desktop */}
      <div className="grid grid-cols-3 gap-2.5 sm:gap-3 lg:grid-cols-4">
        {filteredChannels.map((channel) => {
          const isActive = activeChannel?.id === channel.id;
          return (
            <button
              key={channel.id}
              type="button"
              onClick={() => setActiveChannel(channel)}
              aria-label={`Watch ${channel.name} live`}
              className={`group relative flex aspect-[16/10] flex-col items-center justify-between overflow-hidden rounded-xl border bg-[#131924]/60 p-2 backdrop-blur-md transition duration-200 hover:border-[#00D2FF] hover:shadow-[0_0_18px_rgba(0,210,255,0.32)] sm:p-2.5 ${
                isActive
                  ? "border-[#00D2FF] shadow-[0_0_20px_rgba(0,210,255,0.42)]"
                  : "border-white/[0.08]"
              }`}
            >
              {/* Tiny red • LIVE dot */}
              <span
                className="absolute right-1.5 top-1.5 h-2 w-2 rounded-full bg-red-500 shadow-[0_0_8px_#ef4444]"
                aria-hidden="true"
              />

              {/* Centered object-contain logo */}
              <div className="flex min-h-0 flex-1 items-center justify-center w-full px-1 pt-1">
                {channel.logoUrl ? (
                  <img
                    src={channel.logoUrl}
                    alt={channel.name}
                    loading="lazy"
                    className="max-h-full max-w-full object-contain transition-transform duration-200 group-hover:scale-105"
                  />
                ) : (
                  <span className="text-sm font-black uppercase tracking-wider text-zinc-200">
                    {channel.name.slice(0, 3)}
                  </span>
                )}
              </div>

              {/* Single-line truncated uppercase channel name */}
              <span className="w-full truncate pt-1 text-center text-[10px] font-bold uppercase tracking-wide text-zinc-100 sm:text-[11px]">
                {channel.name}
              </span>
            </button>
          );
        })}
      </div>

      {activeChannel && (
        <LiveTVPlayerModal
          channel={activeChannel}
          channels={filteredChannels}
          onSelectChannel={setActiveChannel}
          onClose={() => setActiveChannel(null)}
        />
      )}
    </section>
  );
};
