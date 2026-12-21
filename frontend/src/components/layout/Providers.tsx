"use client";

import React, { useState } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { ThemeProvider } from "@/lib/theme/theme-provider";
import { ThemeCustomizer } from "@/components/layout/ThemeCustomizer";
import { CustomCursor, RevealObserver } from "@/components/motion";

export function Providers({ children }: { children: React.ReactNode }) {
  const [queryClient] = useState(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: {
            staleTime: 30_000,
            retry: 1,
          },
        },
      }),
  );

  return (
    <QueryClientProvider client={queryClient}>
      <ThemeProvider>
        {children}
        <RevealObserver />
        <CustomCursor />
        <ThemeCustomizer />
      </ThemeProvider>
    </QueryClientProvider>
  );
}
