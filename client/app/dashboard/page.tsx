"use client";

import { RequireAuth } from "@/components/providers/require-auth";
import { AppShell } from "@/components/layout/app-shell";

export default function DashboardPage() {
  return (
    <RequireAuth>
      <AppShell hideHeader>
        <main className="p-6">
          <h1 className="text-2xl font-semibold">Dashboard</h1>
        </main>
      </AppShell>
    </RequireAuth>
  );
}
