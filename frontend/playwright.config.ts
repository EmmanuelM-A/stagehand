import { defineConfig, devices } from "@playwright/test";

const BASE_URL = "http://localhost:5173";

/**
 * End-to-end tests against the real stack. Start the infrastructure (docker compose), the gateway and the worker
 * first; Playwright starts the Vite dev server, or reuses one that's already running.
 */
export default defineConfig({
    testDir: "./tests/e2e",
    globalSetup: "./tests/e2e/global-setup.ts",
    timeout: 60_000,
    expect: { timeout: 15_000 },
    workers: 2,
    reporter: [["list"], ["html", { open: "never" }]],
    use: {
        baseURL: BASE_URL,
        trace: "retain-on-failure",
    },
    projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }],
    webServer: {
        command: "npm run dev",
        url: BASE_URL,
        reuseExistingServer: true,
    },
});
