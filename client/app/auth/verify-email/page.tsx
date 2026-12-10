"use client";

import { FormEvent, useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMutation, useQueryClient } from "@tanstack/react-query";

import { BrandMark } from "@/components/layout/app-shell";
import { ModeToggle } from "@/components/ui/mode-toggle";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Spinner } from "@/components/ui/spinner";
import { api, ApiError } from "@/lib/api";
import { queryKeys } from "@/lib/query-keys";
import { setAuthCookie } from "@/hooks/use-auth";

export default function VerifyEmailPage() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const [code, setCode] = useState("");
  const [email, setEmail] = useState<string | null>(null);
  const [statusError, setStatusError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    api.emailCodeStatus()
      .then((result) => {
        if (active) setEmail(result.email);
      })
      .catch((error: unknown) => {
        if (!active) return;
        setStatusError(error instanceof ApiError ? error.message : "No active verification code. Sign in again.");
      });
    return () => { active = false; };
  }, []);

  const verify = useMutation({
    mutationFn: (value: string) => api.verifyEmailCode(value),
    onSuccess: async () => {
      setAuthCookie(true);
      await queryClient.invalidateQueries({ queryKey: queryKeys.auth.all });
      router.replace("/dashboard");
    },
  });

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    verify.mutate(code.trim());
  }

  return (
    <div className="relative flex min-h-svh flex-col bg-background">
      <header className="flex h-14 items-center justify-between px-4">
        <Link href="/"><BrandMark /></Link>
        <ModeToggle />
      </header>
      <main className="flex flex-1 items-center justify-center px-4 py-10">
        <Card className="w-full max-w-sm border-border/70 bg-card/90 shadow-lg">
          <CardHeader className="text-center">
            <CardTitle>Check your email</CardTitle>
            <CardDescription>
              Enter the six-digit code we sent to {email ?? "your verified email address"}.
            </CardDescription>
          </CardHeader>
          <CardContent>
            {statusError ? (
              <Alert variant="destructive">
                <AlertTitle>Verification unavailable</AlertTitle>
                <AlertDescription>{statusError}</AlertDescription>
              </Alert>
            ) : (
              <form onSubmit={handleSubmit} className="space-y-4">
                <Input
                  aria-label="Email verification code"
                  autoComplete="one-time-code"
                  inputMode="numeric"
                  maxLength={6}
                  pattern="[0-9]{6}"
                  placeholder="000000"
                  required
                  value={code}
                  onChange={(event) => setCode(event.target.value.replace(/\D/g, ""))}
                />
                {verify.isError && (
                  <Alert variant="destructive">
                    <AlertTitle>Could not verify code</AlertTitle>
                    <AlertDescription>
                      {verify.error instanceof Error ? verify.error.message : "Please try again."}
                    </AlertDescription>
                  </Alert>
                )}
                <Button type="submit" className="w-full" disabled={verify.isPending || code.length !== 6}>
                  {verify.isPending ? <Spinner className="size-4" /> : "Verify and sign in"}
                </Button>
              </form>
            )}
            <p className="mt-4 text-center text-sm text-muted-foreground">
              <Link className="underline underline-offset-4" href="/login">Back to sign in</Link>
            </p>
          </CardContent>
        </Card>
      </main>
    </div>
  );
}
