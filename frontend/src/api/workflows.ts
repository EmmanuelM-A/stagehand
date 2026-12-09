import type {
    CreateWorkflow,
    Execution,
    Page,
    PageParams,
    ReplaceWorkflowSteps,
    StartExecution,
    UpdateWorkflow,
    ViewableWorkflow,
    ViewableWorkflowStep,
} from "@/api/types.ts";
import { api } from "@/api/client.ts";

export async function createWorkflow(body: CreateWorkflow): Promise<ViewableWorkflow> {
    return api.post<ViewableWorkflow>("workflows", body);
}

export async function getWorkflow(workflowId: string): Promise<ViewableWorkflow> {
    return api.get<ViewableWorkflow>(`workflows/${workflowId}`);
}

export async function listWorkflows(params?: PageParams): Promise<Page<ViewableWorkflow>> {
    return api.get<Page<ViewableWorkflow>>("workflows", { query: params });
}

export async function listWorkflowSteps(
    workflowId: string,
    params?: PageParams,
): Promise<Page<ViewableWorkflowStep>> {
    return api.get<Page<ViewableWorkflowStep>>(`workflows/${workflowId}/steps`, { query: params });
}

export async function listAllWorkflowSteps(workflowId: string): Promise<ViewableWorkflowStep[]> {
    return api.get<ViewableWorkflowStep[]>(`workflows/${workflowId}/all-steps`);
}

export async function updateWorkflow(workflowId: string, body: UpdateWorkflow): Promise<ViewableWorkflow> {
    return api.patch<ViewableWorkflow>(`workflows/${workflowId}`, body);
}

export async function replaceWorkflowSteps(
    workflowId: string,
    body: ReplaceWorkflowSteps,
): Promise<ViewableWorkflowStep[]> {
    return api.put<ViewableWorkflowStep[]>(`workflows/${workflowId}/steps`, body);
}

export async function deleteWorkflow(workflowId: string): Promise<void> {
    await api.delete<void>(`workflows/${workflowId}`);
}

export async function startExecution(workflowId: string, body?: StartExecution): Promise<Execution> {
    return api.post<Execution>(`workflows/${workflowId}/executions`, body);
}

export async function listExecutions(workflowId: string, params?: PageParams): Promise<Page<Execution>> {
    return api.get<Page<Execution>>(`workflows/${workflowId}/executions`, { query: params });
}
