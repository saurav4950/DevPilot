"use client";

import { MessageSquarePlus } from "lucide-react";

import { IndexStatusBadge } from "@/components/dashboard/repo-status";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { useChatSessions, useCreateChatSession } from "@/hooks/use-chat";
import type { Repository } from "@/lib/api";

export function ChatSidebar({
  repo,
  sessionId,
  onSelectSession,
}: {
  repo: Repository;
  sessionId: string | null;
  onSelectSession: (id: string) => void;
}) {
  const sessionsQuery = useChatSessions(repo.id, repo.indexStatus === "READY");
  const createSession = useCreateChatSession(repo.id);

  return (
    <aside className="flex max-h-56 w-full shrink-0 flex-col border-b bg-muted/15 md:max-h-none md:w-72 md:border-b-0 md:border-r">
      <div className="space-y-3 border-b p-4">
        <div className="flex items-start justify-between gap-2">
          <div className="min-w-0">
            <p className="truncate text-sm font-medium">{repo.name}</p>
            <p className="truncate text-xs text-muted-foreground">{repo.owner}</p>
          </div>
          <IndexStatusBadge status={repo.indexStatus} />
        </div>
        <Button
          className="w-full"
          size="sm"
          variant="outline"
          disabled={repo.indexStatus !== "READY" || createSession.isPending}
          onClick={() =>
            createSession.mutate(undefined, {
              onSuccess: (session) => onSelectSession(session.id),
            })
          }
        >
          <MessageSquarePlus data-icon="inline-start" />
          New chat
        </Button>
      </div>

      <div className="min-h-0 flex-1 overflow-y-auto p-3">
        <p className="mb-2 px-2 text-xs font-medium text-muted-foreground">
          Recent chats
        </p>
        {sessionsQuery.isLoading ? (
          <div className="space-y-2 px-1">
            <Skeleton className="h-9 rounded-lg" />
            <Skeleton className="h-9 rounded-lg" />
          </div>
        ) : sessionsQuery.isError ? (
          <p className="px-2 text-xs text-muted-foreground">
            Could not load chats.
          </p>
        ) : sessionsQuery.data?.length ? (
          <div className="space-y-1">
            {sessionsQuery.data.map((session) => (
              <Button
                key={session.id}
                className="w-full justify-start truncate"
                size="sm"
                variant={session.id === sessionId ? "secondary" : "ghost"}
                onClick={() => onSelectSession(session.id)}
              >
                <span className="truncate">{session.title || "New chat"}</span>
              </Button>
            ))}
          </div>
        ) : (
          <p className="px-2 text-xs text-muted-foreground">
            Your conversations will appear here.
          </p>
        )}
      </div>
    </aside>
  );
}
