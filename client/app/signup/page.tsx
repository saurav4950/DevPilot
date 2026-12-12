"use client";

import { useEffect } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { FaApple } from "react-icons/fa";
import { FcGoogle } from "react-icons/fc";

import { BrandMark } from "@/components/layout/app-shell";
import { ModeToggle } from "@/components/ui/mode-toggle";
import { buttonVariants } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Spinner } from "@/components/ui/spinner";
import { useCurrentUser } from "@/hooks/use-auth";
import { getAppleLoginUrl, getGoogleLoginUrl } from "@/lib/api";
import { cn } from "@/lib/utils";

export default function SignupPage() {
  const router = useRouter();
  const { data: user, isLoading } = useCurrentUser();

  useEffect(() => {
    if (!isLoading && user) router.replace("/dashboard");
  }, [isLoading, user, router]);

  return (
    <div className="relative flex min-h-svh flex-col overflow-hidden bg-background">
      <div className="pointer-events-none absolute inset-0 bg-[radial-gradient(ellipse_at_top,oklch(from_var(--primary)_l_c_h/0.1),transparent_55%)]" />

      <header className="relative z-10 flex h-14 items-center justify-between px-4">
        <Link href="/">
          <BrandMark />
        </Link>
        <ModeToggle />
      </header>

      <main className="relative z-10 flex flex-1 items-center justify-center px-4 py-10">
        <Card className="w-full max-w-sm border-border/70 bg-card/90 shadow-lg shadow-foreground/5 backdrop-blur-xl">
          <CardHeader className="space-y-2 text-center">
            <CardTitle className="text-xl">Create your account</CardTitle>
            <CardDescription>
              Sign up with Google or Apple. We’ll email a verification code to the verified address on your account.
            </CardDescription>
          </CardHeader>

          <CardContent className="space-y-4">
            {isLoading ? (
              <div className="flex justify-center py-4">
                <Spinner className="size-6" />
              </div>
            ) : (
              <>
                <a
                  href={getGoogleLoginUrl()}
                  className={cn(
                    buttonVariants({ size: "lg", variant: "outline" }),
                    "inline-flex w-full items-center justify-center gap-2"
                  )}
                >
                  <FcGoogle className="size-5" />
                  Sign up with Google
                </a>

                <a
                  href={getAppleLoginUrl()}
                  className={cn(
                    buttonVariants({ size: "lg", variant: "outline" }),
                    "inline-flex w-full items-center justify-center gap-2"
                  )}
                >
                  <FaApple className="size-5" />
                  Sign up with Apple
                </a>
              </>
            )}

            <p className="pt-2 text-center text-sm text-muted-foreground">
              Already have an account?{" "}
              <Link className="font-medium text-foreground underline underline-offset-4" href="/login">
                Sign in
              </Link>
            </p>
          </CardContent>
        </Card>
      </main>
    </div>
  );
}
