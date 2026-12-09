import type { PageParams } from "@/api/types.ts";

/**
 * Cache keys for every query. Keys are nested, so invalidating a shorter key
 * (e.g. `workflows.lists()`) also invalidates every key that starts with it.
 */
export const queryKeys = {
    auth: {
        me: () => ["auth", "me"] as const,
    },
    workflows: {
        all: () => ["workflows"] as const,
        lists: () => ["workflows", "list"] as const,
        list: (params: PageParams = {}) => ["workflows", "list", params] as const,
        detail: (workflowId: string) => ["workflows", "detail", workflowId] as const,
        stepPages: (workflowId: string) => ["workflows", "detail", workflowId, "steps"] as const,
        steps: (workflowId: string, params: PageParams = {}) =>
            ["workflows", "detail", workflowId, "steps", params] as const,
        allSteps: (workflowId: string) => ["workflows", "detail", workflowId, "all-steps"] as const,
        executionPages: (workflowId: string) => ["workflows", "detail", workflowId, "executions"] as const,
        executions: (workflowId: string, params: PageParams = {}) =>
            ["workflows", "detail", workflowId, "executions", params] as const,
    },
    executions: {
        detail: (executionId: string) => ["executions", executionId] as const,
        jobPages: (executionId: string) => ["executions", executionId, "jobs"] as const,
        jobs: (executionId: string, params: PageParams = {}) => ["executions", executionId, "jobs", params] as const,
    },
    files: {
        lists: () => ["files", "list"] as const,
        list: (params: PageParams = {}) => ["files", "list", params] as const,
        detail: (fileId: string) => ["files", "detail", fileId] as const,
    },
};
