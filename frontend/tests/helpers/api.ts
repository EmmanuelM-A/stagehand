import { vi } from "vitest";

type Handler = (init: RequestInit) => Response | Promise<Response>;

export const testUser = { id: "user-1", email: "user@example.com", role: "USER", createdAt: "2026-01-01T00:00:00Z" };

export const emptyPage = { content: [], page: { size: 10, number: 0, totalElements: 0, totalPages: 0 } };

export function ok(data: unknown, status = 200): Response {
    return Response.json({ success: true, timestamp: "", message: "OK", data }, { status });
}

export function fail(status: number): Response {
    return Response.json(
        { success: false, timestamp: "", message: "Failed", error: { code: "ERROR", details: null, stackTrace: null } },
        { status },
    );
}

function requestKey(input: string, init?: RequestInit): string {
    return `${init?.method ?? "GET"} ${input.replace(/^\/api\/v1\//, "").split("?")[0]}`;
}

/**
 * Replaces `fetch` with handlers keyed by "METHOD path", where the path is relative to the API base path.
 */
export function stubFetch(handlers: Record<string, Handler>) {
    const fetchMock = vi.fn(async (input: string, init: RequestInit = {}) => {
        const handler = handlers[requestKey(input, init)];
        if (!handler) throw new Error(`Unexpected request: ${requestKey(input, init)}`);

        return handler(init);
    });

    vi.stubGlobal("fetch", fetchMock);

    return {
        requests: () => fetchMock.mock.calls.map(([input, init]) => requestKey(input, init)),
        authorization: (index: number) => new Headers(fetchMock.mock.calls[index][1]?.headers).get("Authorization"),
    };
}
