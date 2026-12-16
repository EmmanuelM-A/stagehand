import { fetchEventSource } from "@microsoft/fetch-event-source";
import type {
    Execution,
    ExecutionEvent,
    ExecutionSnapshot,
    JobExecution,
    Page,
    PageParams,
    RunStatus,
} from "@/api/types.ts";
import { api, getAccessToken, handleUnauthorized, refreshAccessToken } from "@/api/client.ts";
import { settings } from "@/config";

export const TERMINAL_RUN_STATUSES: readonly RunStatus[] = ["COMPLETED", "FAILED", "CANCELLED"];

export async function getExecution(executionId: string): Promise<Execution> {
    return api.get<Execution>(`executions/${executionId}`);
}

export async function listJobExecutions(executionId: string, params?: PageParams): Promise<Page<JobExecution>> {
    return api.get<Page<JobExecution>>(`executions/${executionId}/jobs`, { query: params });
}

export async function cancelExecution(executionId: string): Promise<Execution> {
    return api.post<Execution>(`executions/${executionId}/cancel`);
}

export async function retryExecution(executionId: string): Promise<Execution> {
    return api.post<Execution>(`executions/${executionId}/retry`);
}

export interface ExecutionStreamHandlers {
    onSnapshot: (snapshot: ExecutionSnapshot) => void;
    onRun: (event: ExecutionEvent) => void;
    onJob: (event: ExecutionEvent) => void;
    onOpen: () => void;
    onReconnecting: () => void;
}

class StreamUnauthorizedError extends Error {}

class StreamFatalError extends Error {}

class StreamClosedEarlyError extends Error {}

/**
 * Streams live updates for an execution until it reaches a terminal status or `signal` is aborted.
 * Reconnects on network errors and server timeouts, and refreshes the access token on 401.
 */
export async function streamExecution(
    executionId: string,
    handlers: ExecutionStreamHandlers,
    signal: AbortSignal,
): Promise<void> {
    let finished = false;

    while (!signal.aborted) {
        try {
            await fetchEventSource(`${settings.api.BASE_PATH}/executions/${executionId}/stream`, {
                signal,
                openWhenHidden: true,
                headers: { Authorization: `Bearer ${getAccessToken() ?? ""}` },

                async onopen(response) {
                    const contentType = response.headers.get("content-type") ?? "";
                    if (response.ok && contentType.startsWith("text/event-stream")) {
                        handlers.onOpen();
                        return;
                    }
                    if (response.status === 401) throw new StreamUnauthorizedError();
                    if (response.status >= 400 && response.status < 500) {
                        throw new StreamFatalError(`Execution stream rejected with status ${response.status}`);
                    }
                    throw new Error(`Execution stream failed to open with status ${response.status}`);
                },

                onmessage(message) {
                    if (!message.data) return;

                    switch (message.event) {
                        case "snapshot": {
                            const snapshot = JSON.parse(message.data) as ExecutionSnapshot;
                            finished = TERMINAL_RUN_STATUSES.includes(snapshot.execution.status);
                            handlers.onSnapshot(snapshot);
                            break;
                        }
                        case "run": {
                            const event = JSON.parse(message.data) as ExecutionEvent;
                            finished = event.runStatus !== null && TERMINAL_RUN_STATUSES.includes(event.runStatus);
                            handlers.onRun(event);
                            break;
                        }
                        case "job":
                            handlers.onJob(JSON.parse(message.data) as ExecutionEvent);
                            break;
                    }
                },

                onclose() {
                    if (!finished) throw new StreamClosedEarlyError();
                },

                onerror(error) {
                    if (error instanceof StreamUnauthorizedError || error instanceof StreamFatalError) throw error;
                    handlers.onReconnecting();
                },
            });

            return;
        } catch (error) {
            if (signal.aborted) return;
            if (!(error instanceof StreamUnauthorizedError)) throw error;

            if (!(await refreshAccessToken())) {
                handleUnauthorized();
                return;
            }
            handlers.onReconnecting();
        }
    }
}
