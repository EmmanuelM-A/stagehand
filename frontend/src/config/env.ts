import { z } from "zod";

/**
 * Environment variables schema for the frontend application.
 */
export const envSchema = z.object({
    // Server
    VITE_API_BASE_PATH: z.string().startsWith("/").default("/api/v1"),
});
