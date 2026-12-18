"use client";

import { Bot, FileCode2, UserRound } from "lucide-react";
import { useEffect, useRef } from "react";

import { Skeleton } from "@/components/ui/skeleton";
import type { ChatMessage, Repository } from "@/lib/api";

export function ChatMessages({
  repo,
  messages,
  streamText,
  isLoading,
}: {
  repo: Repository;
  messages: ChatMessage[];
  streamText: string;
  isLoading: boolean;
}) {
  const bottomRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: "smooth", block: "end" });
  }, [messages, streamText]);

  return (
    <div className="min-h-0 flex-1 overflow-y-auto px-4 py-6">
      <div className="mx-auto flex max-w-3xl flex-col gap-5">
        {isLoading ? (
          <div className="space-y-4">
            <Skeleton className="h-20 w-3/4 rounded-2xl" />
            <Skeleton className="ml-auto h-16 w-2/3 rounded-2xl" />
          </div>
        ) : messages.length === 0 && !streamText ? (
          <div className="flex flex-1 flex-col items-center justify-center gap-3 py-20 text-center">
            <div className="flex size-12 items-center justify-center rounded-2xl border bg-card">
              <Bot className="size-5 text-muted-foreground" />
            </div>
            <div>
              <h2 className="font-medium">Ask about {repo.name}</h2>
              <p className="mt-1 max-w-sm text-sm text-muted-foreground">
                Ask a question about the code, files, or design of this repository.
              </p>
            </div>
          </div>
        ) : (
          messages.map((message) => {
            const isUser = message.role === "USER";
            return (
              <article
                key={message.id}
                className={`flex gap-3 ${isUser ? "justify-end" : "justify-start"}`}
              >
                {!isUser && (
                  <div className="mt-1 flex size-8 shrink-0 items-center justify-center rounded-xl border bg-card">
                    <Bot className="size-4 text-muted-foreground" />
                  </div>
                )}
                <div
                  className={`max-w-[85%] min-w-0 rounded-2xl border px-4 py-3 ${
                    isUser ? "bg-primary text-primary-foreground" : "bg-card"
                  }`}
                >
                  <p className="whitespace-pre-wrap break-words text-sm leading-6">
                    {message.content}
                  </p>
                  {!isUser && message.citations.length > 0 && (
                    <div className="mt-3 flex flex-wrap gap-1.5 border-t pt-2">
                      {message.citations.map((citation, index) => (
                        <span
                          key={`${citation.filePath}-${citation.startLine}-${index}`}
                          className="inline-flex max-w-full items-center gap-1 rounded-md border bg-background/70 px-2 py-1 text-xs text-muted-foreground"
                          title={citation.filePath}
                        >
                          <FileCode2 className="size-3 shrink-0" />
                          <span className="truncate">{citation.filePath}</span>
                          {citation.startLine != null && (
                            <span className="shrink-0">:{citation.startLine}</span>
                          )}
                        </span>
                      ))}
                    </div>
                  )}
                </div>
                {isUser && (
                  <div className="mt-1 flex size-8 shrink-0 items-center justify-center rounded-xl border bg-card">
                    <UserRound className="size-4 text-muted-foreground" />
                  </div>
                )}
              </article>
            );
          })
        )}

        {streamText && (
          <article className="flex justify-start gap-3">
            <div className="mt-1 flex size-8 shrink-0 items-center justify-center rounded-xl border bg-card">
              <Bot className="size-4 text-muted-foreground" />
            </div>
            <div className="max-w-[85%] rounded-2xl border bg-card px-4 py-3">
              <p className="whitespace-pre-wrap break-words text-sm leading-6">
                {streamText}
              </p>
            </div>
          </article>
        )}
        <div ref={bottomRef} />
      </div>
    </div>
  );
}
