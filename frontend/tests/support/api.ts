import { vi } from "vitest";

type Handler = (init: RequestInit, url: URL) => Response | Promise<Response>;

export const testUser = { id: "user-1", email: "user@example.com", role: "USER", createdAt: "2026-01-01T00:00:00Z" };

export const emptyPage = { content: [], page: { size: 10, number: 0, totalElements: 0, totalPages: 0 } };

export function testWorkflow(n: number) {
    return {
        id: `workflow-${n}`,
        userId: testUser.id,
        name: `Workflow ${n}`,
        createdAt: "2026-01-01T00:00:00Z",
        version: 0,
    };
}

export function testFile(n: number) {
    return {
        id: `file-${n}`,
        userId: testUser.id,
        originalFilename: `file-${n}.csv`,
        contentType: "text/csv",
        uploadedAt: "2026-01-01T00:00:00Z",
    };
}

export function testStep(stepType: string, stepOrder = 0) {
    return { id: `step-${stepOrder}`, stepOrder, stepType, config: null };
}

export function testRun(id: string, workflowId = "workflow-1") {
    return {
        id,
        workflowId,
        status: "PENDING",
        startedAt: null,
        finishedAt: null,
        inputFileId: null,
        reportFileId: null,
    };
}

export function testJob(stepOrder: number, stepType: string, status = "PENDING") {
    return {
        id: `job-${stepOrder}`,
        stepId: `step-${stepOrder}`,
        stepOrder,
        stepType,
        status,
        attemptCount: 1,
        lastError: null as string | null,
        startedAt: null,
        finishedAt: null,
    };
}

export function page<T>(content: T[], number: number, totalElements: number, size = 10) {
    return { content, page: { size, number, totalElements, totalPages: Math.ceil(totalElements / size) } };
}

export function ok(data: unknown, status = 200): Response {
    return Response.json({ success: true, timestamp: "", message: "OK", data }, { status });
}

export function noContent(): Response {
    return new Response(null, { status: 204 });
}

export function fail(status: number, code = "ERROR", details: Record<string, string> | null = null): Response {
    return Response.json(
        { success: false, timestamp: "", message: "Failed", error: { code, details, stackTrace: null } },
        { status },
    );
}

/**
 * A server-sent event stream the test writes to. It stays open until `close` is called or the request is aborted.
 */
export function eventStream(init: RequestInit) {
    const encoder = new TextEncoder();
    let controller!: ReadableStreamDefaultController<Uint8Array>;
    let closed = false;
    const body = new ReadableStream<Uint8Array>({
        start: (streamController) => {
            controller = streamController;
        },
    });

    function close() {
        if (closed) return;
        closed = true;
        controller.close();
    }

    init.signal?.addEventListener("abort", close);

    return {
        response: new Response(body, { headers: { "Content-Type": "text/event-stream" } }),
        send: (event: string, data: unknown) =>
            controller.enqueue(encoder.encode(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`)),
        close,
    };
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

        return handler(init, new URL(input, "http://localhost"));
    });

    vi.stubGlobal("fetch", fetchMock);

    return {
        requests: () => fetchMock.mock.calls.map(([input, init]) => requestKey(input, init)),
        authorization: (index: number) => new Headers(fetchMock.mock.calls[index][1]?.headers).get("Authorization"),
    };
}
