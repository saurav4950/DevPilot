import type { ChatMessage } from "@/lib/api";
import { ApiError, getApiBaseUrl } from "@/lib/api";

type StreamChatHandlers = {
  signal?: AbortSignal;
  onUserMessage: (message: ChatMessage) => void;
  onToken: (token: string) => void;
  onAssistantMessage: (message: ChatMessage) => void;
};

type StreamEvent =
  | { type: "user-message"; message: ChatMessage }
  | { type: "token"; token: string }
  | { type: "assistant-message"; message: ChatMessage }
  | { type: "error"; message: string };

export async function streamChatMessage(
  sessionId: string,
  content: string,
  handlers: StreamChatHandlers
) {
  const response = await fetch(
    `${getApiBaseUrl()}/api/chat/sessions/${encodeURIComponent(sessionId)}/messages/stream`,
    {
      method: "POST",
      credentials: "include",
      headers: {
        "Content-Type": "application/json",
        Accept: "text/event-stream",
      },
      body: JSON.stringify({ content }),
      signal: handlers.signal,
    }
  );

  if (!response.ok) {
    let message = response.statusText || "Chat request failed";
    try {
      const body = await response.json();
      message = body.message ?? body.error ?? message;
    } catch {
      // Keep the HTTP status text if the response has no JSON body.
    }
    throw new ApiError(response.status, message);
  }

  if (!response.body) throw new Error("The chat response had no stream body.");

  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";

  const dispatch = (rawEvent: string) => {
    const data = rawEvent
      .split(/\r?\n/)
      .filter((line) => line.startsWith("data:"))
      .map((line) => line.slice(5).trim())
      .join("\n");
    if (!data || data === "[DONE]") return;

    const event = JSON.parse(data) as StreamEvent;
    if (event.type === "user-message") handlers.onUserMessage(event.message);
    else if (event.type === "token") handlers.onToken(event.token);
    else if (event.type === "assistant-message") {
      handlers.onAssistantMessage(event.message);
    } else if (event.type === "error") {
      throw new Error(event.message);
    }
  };

  while (true) {
    const { value, done } = await reader.read();
    buffer += decoder.decode(value, { stream: !done });
    const events = buffer.split(/\r?\n\r?\n/);
    buffer = events.pop() ?? "";
    for (const event of events) dispatch(event);
    if (done) break;
  }
  if (buffer.trim()) dispatch(buffer);
}
