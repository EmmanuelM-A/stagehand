import { cleanup } from "@testing-library/react";
import { afterEach, vi } from "vitest";
import { setAccessToken } from "@/api/client.ts";
import { queryClient } from "@/lib/queryClient.ts";

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    setAccessToken(null);
    queryClient.clear();
});
