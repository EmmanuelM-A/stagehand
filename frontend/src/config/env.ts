import { z } from "zod";

/**
 * Environment variables schema for the frontend application.
 */
export const envSchema = z.object({
    // Server
    VITE_API_BASE_PATH: z.string().startsWith("/").default("/api/v1"),

    // Files (keep in step with the gateway's MAX_FILE_SIZE)
    VITE_MAX_UPLOAD_SIZE_MB: z.coerce.number().positive().default(10),
});
