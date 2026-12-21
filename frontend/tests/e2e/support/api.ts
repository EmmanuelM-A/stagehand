import { readFileSync } from "node:fs";
import { expect, type APIRequestContext, type APIResponse } from "@playwright/test";
import type { TestUser } from "./users.ts";

export const SAMPLE_CSV = new URL("../../../../data/sample/products.csv", import.meta.url);

export interface StepInput {
    stepType: "VALIDATE" | "TRANSFORM" | "GENERATE_REPORT" | "NOTIFY";
    config: object;
}

async function data<T>(response: APIResponse): Promise<T> {
    await expect(response).toBeOK();
    return (await response.json() as { data: T }).data;
}

/**
 * Sets up test data through the gateway as `user`, so a test only drives the UI it is about.
 */
export async function apiAs(request: APIRequestContext, user: TestUser) {
    const { accessToken } = await data<{ accessToken: string }>(
        await request.post("/api/v1/auth/login", { data: user }),
    );
    const headers = { Authorization: `Bearer ${accessToken}` };

    return {
        createWorkflow: async (name: string, steps: StepInput[]) => data<{ id: string }>(
            await request.post("/api/v1/workflows", {
                headers,
                data: { name, steps: steps.map(step => ({ ...step, config: JSON.stringify(step.config) })) },
            }),
        ),
        uploadSampleCsv: async () => data<{ id: string }>(
            await request.post("/api/v1/files", {
                headers,
                multipart: {
                    file: { name: "products.csv", mimeType: "text/csv", buffer: readFileSync(SAMPLE_CSV) },
                },
            }),
        ),
        startRun: async (workflowId: string, fileId?: string) => data<{ id: string }>(
            await request.post(`/api/v1/workflows/${workflowId}/executions`, {
                headers,
                data: fileId ? { fileId } : {},
            }),
        ),
        runStatus: async (runId: string) =>
            (await data<{ status: string }>(await request.get(`/api/v1/executions/${runId}`, { headers }))).status,
    };
}
