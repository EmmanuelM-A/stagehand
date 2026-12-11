/// <reference types="vitest/config" />
import path from "path";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig, loadEnv } from "vite";

export default defineConfig(({ mode }) => {
    const env = loadEnv(mode, process.cwd(), "");

    return {
        plugins: [react(), tailwindcss()],
        resolve: {
            alias: {
                "@": path.resolve(import.meta.dirname, "./src"),
            },
        },
        test: {
            environment: "jsdom",
            setupFiles: ["./tests/setup.ts"],
        },
        server: {
            proxy: {
                "/api": { target: env.API_BASE_URL, changeOrigin: true },
            },
        },
    };
});
