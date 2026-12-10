export const queryKeys = {
  auth: {
    all: ["auth"] as const,
    me: () => ["auth", "me"] as const,
  },
  repos: {
    all: ["repos"] as const,
    list: () => ["repos", "list"] as const,
    detail: (repoId: string) => ["repos", "detail", repoId] as const,
    status: (repoId: string) => ["repos", "status", repoId] as const,
  },
  chat: {
    all: ["chat"] as const,
    sessions: (repositoryId: string) =>
      ["chat", "sessions", repositoryId] as const,
    messages: (sessionId: string) => ["chat", "messages", sessionId] as const,
  },
} as const;
