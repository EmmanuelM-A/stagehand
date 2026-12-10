import type {
    CreateWorkflow,
    Execution,
    Page,
    PageParams,
    ReplaceWorkflowSteps,
    StartExecution,
    StepConfig,
    UpdateWorkflow,
    ViewableWorkflow,
    ViewableWorkflowStep,
} from "@/api/types.ts";
import { api } from "@/api/client.ts";

type WorkflowStepDto = Omit<ViewableWorkflowStep, "config"> & { config: string | null };

function parseStep(step: WorkflowStepDto): ViewableWorkflowStep {
    return { ...step, config: step.config ? (JSON.parse(step.config) as StepConfig) : {} };
}

function stringifyConfigs<T extends { config?: StepConfig }>(steps: T[]) {
    return steps.map(step => ({ ...step, config: step.config && JSON.stringify(step.config) }));
}

export async function createWorkflow(body: CreateWorkflow): Promise<ViewableWorkflow> {
    return api.post<ViewableWorkflow>("workflows", { ...body, steps: stringifyConfigs(body.steps) });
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
    const page = await api.get<Page<WorkflowStepDto>>(`workflows/${workflowId}/steps`, { query: params });
    return { ...page, content: page.content.map(parseStep) };
}

export async function listAllWorkflowSteps(workflowId: string): Promise<ViewableWorkflowStep[]> {
    const steps = await api.get<WorkflowStepDto[]>(`workflows/${workflowId}/all-steps`);
    return steps.map(parseStep);
}

export async function updateWorkflow(workflowId: string, body: UpdateWorkflow): Promise<ViewableWorkflow> {
    return api.patch<ViewableWorkflow>(`workflows/${workflowId}`, body);
}

export async function replaceWorkflowSteps(
    workflowId: string,
    body: ReplaceWorkflowSteps,
): Promise<ViewableWorkflowStep[]> {
    const steps = await api.put<WorkflowStepDto[]>(`workflows/${workflowId}/steps`, {
        ...body,
        steps: stringifyConfigs(body.steps),
    });
    return steps.map(parseStep);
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
