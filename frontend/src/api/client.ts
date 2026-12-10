import { settings } from "@/config";

/**
 * Defines the shape of a successful api response.
 */
interface SuccessEnvelope<T> {
    success: true;
    timestamp: string;
    message: string;
    data: T;
}

/**
 * Defines the shape of a failed api response.
 */
interface ErrorEnvelope {
    success: false;
    timestamp: string;
    message: string;
    error: {
        code: string;
        details: Record<string, string> | null;
        stackTrace: string | null;
    };
}

type Envelope<T> = SuccessEnvelope<T> | ErrorEnvelope;

export class ApiError extends Error {
    readonly status: number;
    readonly code: string | null;
    readonly details: Record<string, string> | null;

    constructor(
        message: string,
        status: number,
        code: string | null,
        details: Record<string, string> | null,
    ) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = details;
        this.name = "ApiError";
    }
}

/**
 * A simple in-memory store for the access token. This is used by the api client to set
 * the `Authorization` header on requests.
 */
let accessToken: string | null = null;

export function getAccessToken(): string | null {
    return accessToken;
}

export function setAccessToken(token: string | null): void {
    accessToken = token;
}

/**
 * Called when a request fails with 401 and the session can't be refreshed,
 * so the app can send the user to the login page.
 */
let onUnauthorized: (() => void) | null = null;

export function setOnUnauthorized(handler: (() => void) | null): void {
    onUnauthorized = handler;
}

export function handleUnauthorized(): void {
    onUnauthorized?.();
}

type Query = Record<string, string | number | boolean | undefined>;

function buildUrl(path: string, query?: Query): string {
    const base = settings.api.BASE_PATH.replace(/\/+$/, "");
    const cleanPath = path.replace(/^\/+/, "");
    const params = new URLSearchParams();

    for (const [key, value] of Object.entries(query ?? {})) {
        if (value !== undefined) params.set(key, String(value));
    }

    const qs = params.toString();
    return `${base}/${cleanPath}${qs ? `?${qs}` : ""}`;
}

type Method = "GET" | "POST" | "PUT" | "PATCH" | "DELETE";

interface RequestOptions {
    method?: Method;
    body?: unknown;
    query?: Query;
    signal?: AbortSignal;
}

function send(path: string, { method = "GET", body, query, signal }: RequestOptions): Promise<Response> {
    const headers = new Headers();
    const isForm = body instanceof FormData;

    if (body !== undefined && !isForm) headers.set("Content-Type", "application/json");
    if (accessToken) headers.set("Authorization", `Bearer ${accessToken}`);

    return fetch(buildUrl(path, query), {
        method,
        headers,
        signal,
        body: body === undefined ? undefined : isForm ? body : JSON.stringify(body),
    });
}

let refreshInFlight: Promise<boolean> | null = null;

export function refreshAccessToken(): Promise<boolean> {
    // If a refresh request is already in flight, return the existing promise.
    // Otherwise, create a new promise and store it in the `refreshInFlight` variable.
    refreshInFlight ??= (async () => {
        try {
            const response = await send("auth/refresh-token", { method: "POST" });
            const envelope = await parseEnvelope<{ accessToken: string }>(response);

            if (response.ok && envelope?.success) {
                setAccessToken(envelope.data.accessToken);
                return true;
            }

            setAccessToken(null);
            return false;
        } catch {
            setAccessToken(null);
            return false;
        } finally {
            refreshInFlight = null;
        }
    })();

    return refreshInFlight;
}

async function parseEnvelope<T>(response: Response): Promise<Envelope<T> | null> {
    const text = await response.text();
    if (!text) return null;

    try {
        return JSON.parse(text) as Envelope<T>;
    } catch {
        return null;
    }
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
    let response = await send(path, options);

    const isAuthEndpoint = path.replace(/^\/+/, "").startsWith("auth/");
    if (response.status === 401 && !isAuthEndpoint && await refreshAccessToken()) {
        response = await send(path, options);
    }

    if (response.status === 401 && !isAuthEndpoint) {
        handleUnauthorized();
    }

    if (response.status === 204) { // No Content from a DELETE request
        return undefined as T;
    }

    const envelope = await parseEnvelope<T>(response);

    if (!response.ok || !envelope?.success) {
        throw new ApiError(
            envelope?.message || response.statusText || "Request failed",
            response.status,
            envelope && !envelope.success ? envelope.error.code : null,
            envelope && !envelope.success ? envelope.error.details : null,
        );
    }

    return envelope.data;
}

export const api = {
    get: <T>(path: string, options?: Omit<RequestOptions, "method" | "body">) =>
        request<T>(path, { ...options, method: "GET" }),
    post: <T>(path: string, body?: unknown, options?: Omit<RequestOptions, "method" | "body">) =>
        request<T>(path, { ...options, method: "POST", body }),
    put: <T>(path: string, body?: unknown, options?: Omit<RequestOptions, "method" | "body">) =>
        request<T>(path, { ...options, method: "PUT", body }),
    patch: <T>(path: string, body?: unknown, options?: Omit<RequestOptions, "method" | "body">) =>
        request<T>(path, { ...options, method: "PATCH", body }),
    delete: <T>(path: string, options?: Omit<RequestOptions, "method" | "body">) =>
        request<T>(path, { ...options, method: "DELETE" }),
};
