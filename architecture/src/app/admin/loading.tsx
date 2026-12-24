import React from "react";

export default function AdminLoading() {
  return (
    <div className="space-y-4 p-6 animate-pulse">
      <div className="h-8 w-56 rounded-xl bg-zinc-800" />
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        <div className="h-24 rounded-2xl bg-zinc-900" />
        <div className="h-24 rounded-2xl bg-zinc-900" />
        <div className="h-24 rounded-2xl bg-zinc-900" />
        <div className="h-24 rounded-2xl bg-zinc-900" />
      </div>
      <div className="h-64 rounded-2xl bg-zinc-900" />
    </div>
  );
}
