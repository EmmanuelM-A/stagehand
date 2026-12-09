import type { Execution, JobExecution, Page, PageParams } from "@/api/types.ts";
import { api } from "@/api/client.ts";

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
