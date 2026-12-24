"use client";

import React from "react";

export default function AdminError({
  error,
  reset
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  return (
    <div className="mx-auto max-w-xl rounded-2xl border border-red-500/40 bg-zinc-950 p-6 text-center text-white">
      <h2 className="text-lg font-extrabold text-red-400">Admin Console Error</h2>
      <p className="mt-2 text-xs text-zinc-400">
        {error.message || "An unexpected error occurred while loading admin diagnostics."}
      </p>
      <div className="mt-4 flex justify-center gap-3">
        <button
          type="button"
          onClick={() => reset()}
          className="rounded-xl bg-red-600 px-4 py-2 text-xs font-bold text-white hover:bg-red-500"
        >
          Retry
        </button>
        <a
          href="/"
          className="rounded-xl border border-white/15 bg-zinc-900 px-4 py-2 text-xs font-semibold text-zinc-200 hover:border-white/30"
        >
          Back to Home
        </a>
      </div>
    </div>
  );
}
