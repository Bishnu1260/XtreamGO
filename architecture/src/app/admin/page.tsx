"use client";

import React, { useEffect, useState } from "react";
import { parseM3U8Playlist, type M3U8ParseResult } from "../../lib/m3u8Parser";

type AdminTab = "health" | "providers" | "overrides" | "m3u8" | "audits";

interface HealthPayload {
  status: string;
  latencyMs: number;
  checks?: {
    providers: number;
    activeMedia: number;
    missingPrimaryProvider: number;
    missingImdbAndTmdb: number;
    activeLiveChannels: number;
  };
}

/**
 * Isolated Next.js /admin workspace (NOT linked in Android viewer app or public viewer navbar).
 * Enforces deterministic inline auth error rendering (zero redirect loops) when /api/admin/health
 * returns 401 or 403.
 */
export default function AdminPage() {
  const [tab, setTab] = useState<AdminTab>("health");
  const [authState, setAuthState] = useState<"checking" | "ok" | "unauthorized" | "forbidden">("checking");
  const [health, setHealth] = useState<HealthPayload | null>(null);
  const [m3u8Text, setM3u8Text] = useState("");
  const [preview, setPreview] = useState<M3U8ParseResult | null>(null);
  const [overrideMediaId, setOverrideMediaId] = useState("");
  const [overrideProviderId, setOverrideProviderId] = useState("");
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    fetch("/api/admin/health", { credentials: "include", cache: "no-store" })
      .then(async (res) => {
        if (!active) return;
        if (res.status === 401) return setAuthState("unauthorized");
        if (res.status === 403) return setAuthState("forbidden");
        if (!res.ok) return setAuthState("forbidden");
        const data = (await res.json()) as HealthPayload;
        setHealth(data);
        setAuthState("ok");
      })
      .catch(() => {
        if (active) setAuthState("unauthorized");
      });
    return () => {
      active = false;
    };
  }, []);

  if (authState === "checking") {
    return <div className="p-8 text-center text-xs text-zinc-400">Verifying administrator session...</div>;
  }

  if (authState === "unauthorized" || authState === "forbidden") {
    return (
      <div className="mx-auto mt-12 max-w-md rounded-2xl border border-red-500/40 bg-zinc-950 p-6 text-center text-white">
        <h1 className="text-lg font-extrabold text-red-400">
          {authState === "unauthorized" ? "Sign In Required" : "Access Denied"}
        </h1>
        <p className="mt-2 text-xs text-zinc-400">
          {authState === "unauthorized"
            ? "Authenticate with an authorized administrator session to open /admin."
            : "This account does not have administrator privileges."}
        </p>
        <a
          href="/"
          className="mt-4 inline-block rounded-xl border border-white/15 bg-zinc-900 px-4 py-2 text-xs font-semibold text-white hover:border-white/30"
        >
          Return to Viewer Home
        </a>
      </div>
    );
  }

  const handlePreviewM3U8 = () => {
    setNotice(null);
    setPreview(parseM3U8Playlist(m3u8Text));
  };

  const handleCommitM3U8 = async () => {
    setNotice(null);
    const res = await fetch("/api/admin/m3u8", {
      method: "POST",
      credentials: "include",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ playlistText: m3u8Text, commit: true })
    });
    const data = await res.json().catch(() => ({}));
    setNotice(res.ok ? `Imported ${data.upserted ?? 0} live channels.` : data.error || "Import failed.");
  };

  const handleOverrideSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setNotice(null);
    const res = await fetch("/api/admin/overrides/primary-provider", {
      method: "POST",
      credentials: "include",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        mediaItemId: overrideMediaId.trim(),
        providerId: Number(overrideProviderId)
      })
    });
    const data = await res.json().catch(() => ({}));
    setNotice(res.ok ? "Primary provider updated." : data.error || "Override failed.");
  };

  return (
    <main className="mx-auto max-w-6xl space-y-6 p-4 sm:p-6 text-white">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-extrabold">XtreamGO Admin</h1>
        <div className="flex flex-wrap gap-2">
          {(["health", "providers", "overrides", "m3u8", "audits"] as AdminTab[]).map((t) => (
            <button
              key={t}
              type="button"
              onClick={() => setTab(t)}
              className={`rounded-lg border px-3 py-1.5 text-xs font-semibold uppercase ${
                tab === t
                  ? "border-red-500 bg-red-600 text-white"
                  : "border-white/10 bg-zinc-900 text-zinc-300 hover:border-white/25"
              }`}
            >
              {t}
            </button>
          ))}
        </div>
      </div>

      {notice && (
        <div className="rounded-xl border border-[#00D2FF]/40 bg-[#00D2FF]/10 px-4 py-2 text-xs text-[#00D2FF]">
          {notice}
        </div>
      )}

      {tab === "health" && health && (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
          <div className="rounded-2xl border border-white/10 bg-zinc-900 p-4">
            <p className="text-xs text-zinc-400">Status</p>
            <p className="mt-1 text-lg font-extrabold uppercase text-emerald-400">{health.status}</p>
          </div>
          <div className="rounded-2xl border border-white/10 bg-zinc-900 p-4">
            <p className="text-xs text-zinc-400">Active Media</p>
            <p className="mt-1 text-lg font-extrabold">{health.checks?.activeMedia ?? 0}</p>
          </div>
          <div className="rounded-2xl border border-white/10 bg-zinc-900 p-4">
            <p className="text-xs text-zinc-400">Live Channels</p>
            <p className="mt-1 text-lg font-extrabold">{health.checks?.activeLiveChannels ?? 0}</p>
          </div>
          <div className="rounded-2xl border border-white/10 bg-zinc-900 p-4">
            <p className="text-xs text-zinc-400">Missing Primary</p>
            <p className="mt-1 text-lg font-extrabold text-amber-400">{health.checks?.missingPrimaryProvider ?? 0}</p>
          </div>
        </div>
      )}

      {tab === "overrides" && (
        <form onSubmit={handleOverrideSubmit} className="space-y-3 rounded-2xl border border-white/10 bg-zinc-900 p-5 max-w-lg">
          <h2 className="text-sm font-bold">Manual Primary Provider Override</h2>
          <input
            type="text"
            required
            placeholder="Media Item UUID"
            value={overrideMediaId}
            onChange={(e) => setOverrideMediaId(e.target.value)}
            className="w-full rounded-xl border border-white/10 bg-zinc-950 px-3 py-2 text-xs"
          />
          <input
            type="number"
            required
            min={1}
            placeholder="Provider ID (e.g. 1 = JioHotstar)"
            value={overrideProviderId}
            onChange={(e) => setOverrideProviderId(e.target.value)}
            className="w-full rounded-xl border border-white/10 bg-zinc-950 px-3 py-2 text-xs"
          />
          <button type="submit" className="rounded-xl bg-red-600 px-4 py-2 text-xs font-bold hover:bg-red-500">
            Save Override
          </button>
        </form>
      )}

      {tab === "m3u8" && (
        <div className="space-y-4 rounded-2xl border border-white/10 bg-zinc-900 p-5">
          <h2 className="text-sm font-bold">M3U8 Playlist Import &amp; Preview</h2>
          <textarea
            rows={8}
            value={m3u8Text}
            onChange={(e) => setM3u8Text(e.target.value)}
            placeholder="#EXTM3U&#10;#EXTINF:-1 tvg-logo=&quot;https://...&quot; group-title=&quot;News&quot; tvg-country=&quot;NP&quot;,Kantipur TV&#10;https://example.com/live/stream.m3u8"
            className="w-full rounded-xl border border-white/10 bg-zinc-950 p-3 font-mono text-xs"
          />
          <div className="flex flex-wrap gap-2">
            <button type="button" onClick={handlePreviewM3U8} className="rounded-xl border border-white/15 bg-zinc-800 px-4 py-2 text-xs font-semibold">
              Preview Playlist
            </button>
            <button type="button" onClick={handleCommitM3U8} className="rounded-xl bg-red-600 px-4 py-2 text-xs font-bold">
              Commit Import
            </button>
          </div>
          {preview && (
            <div className="text-xs text-zinc-300">
              Valid channels: <strong>{preview.channels.length}</strong> &bull; Rejected entries:{" "}
              <strong>{preview.rejected.length}</strong>
            </div>
          )}
        </div>
      )}

      {tab === "providers" && (
        <div className="rounded-2xl border border-white/10 bg-zinc-900 p-5 text-xs text-zinc-300">
          Manage provider sort order, featured rail flags, and the &ldquo;Other / Unassigned&rdquo; fallback row via <code>/api/providers</code>.
        </div>
      )}

      {tab === "audits" && (
        <div className="rounded-2xl border border-white/10 bg-zinc-900 p-5 text-xs text-zinc-300">
          Query <code>/api/admin/audits/sources</code> to inspect titles missing IMDb/TMDB fallback IDs or primary OTT platform assignments.
        </div>
      )}
    </main>
  );
}
