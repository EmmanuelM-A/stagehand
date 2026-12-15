import { envSchema } from "./env";
import { z } from "zod";

const rawEnv = Object.fromEntries(
    Object.entries(import.meta.env)
        .filter(([, value]) => value !== ""),
);

const parsed = envSchema.safeParse(rawEnv);

if (!parsed.success) {
    throw new Error(`Invalid environment variables:\n${z.prettifyError(parsed.error)}`);
}

const env = parsed.data;

export const settings = {
    api: {
        BASE_PATH: env.VITE_API_BASE_PATH,
    },
    files: {
        MAX_UPLOAD_BYTES: env.VITE_MAX_UPLOAD_SIZE_MB * 1024 * 1024,
    },
} as const;
