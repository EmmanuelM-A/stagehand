import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
    createWorkflow,
    deleteWorkflow,
    getWorkflow,
    listAllWorkflowSteps,
    listExecutions,
    listWorkflows,
    listWorkflowSteps,
    replaceWorkflowSteps,
    startExecution,
    updateWorkflow,
} from "@/api/workflows.ts";
import { queryKeys } from "@/api/queryKeys.ts";
import type {
    CreateWorkflow,
    PageParams,
    ReplaceWorkflowSteps,
    StartExecution,
    UpdateWorkflow,
} from "@/api/types.ts";

export function useWorkflows(params?: PageParams) {
    return useQuery({
        queryKey: queryKeys.workflows.list(params),
        queryFn: () => listWorkflows(params),
        placeholderData: keepPreviousData,
    });
}

export function useWorkflow(workflowId: string) {
    return useQuery({
        queryKey: queryKeys.workflows.detail(workflowId),
        queryFn: () => getWorkflow(workflowId),
    });
}

export function useWorkflowSteps(workflowId: string, params?: PageParams) {
    return useQuery({
        queryKey: queryKeys.workflows.steps(workflowId, params),
        queryFn: () => listWorkflowSteps(workflowId, params),
        placeholderData: keepPreviousData,
    });
}

export function useAllWorkflowSteps(workflowId: string) {
    return useQuery({
        queryKey: queryKeys.workflows.allSteps(workflowId),
        queryFn: () => listAllWorkflowSteps(workflowId),
    });
}

export function useWorkflowExecutions(workflowId: string, params?: PageParams) {
    return useQuery({
        queryKey: queryKeys.workflows.executions(workflowId, params),
        queryFn: () => listExecutions(workflowId, params),
        placeholderData: keepPreviousData,
    });
}

export function useCreateWorkflow() {
    const queryClient = useQueryClient();

    return useMutation({
        mutationFn: (body: CreateWorkflow) => createWorkflow(body),
        onSuccess: (workflow) => {
            queryClient.setQueryData(queryKeys.workflows.detail(workflow.id), workflow);
            return queryClient.invalidateQueries({ queryKey: queryKeys.workflows.lists() });
        },
    });
}

export function useUpdateWorkflow() {
    const queryClient = useQueryClient();

    return useMutation({
        mutationFn: ({ workflowId, body }: { workflowId: string; body: UpdateWorkflow }) =>
            updateWorkflow(workflowId, body),
        onSuccess: (workflow) => {
            queryClient.setQueryData(queryKeys.workflows.detail(workflow.id), workflow);
            return queryClient.invalidateQueries({ queryKey: queryKeys.workflows.lists() });
        },
    });
}

export function useReplaceWorkflowSteps() {
    const queryClient = useQueryClient();

    return useMutation({
        mutationFn: ({ workflowId, body }: { workflowId: string; body: ReplaceWorkflowSteps }) =>
            replaceWorkflowSteps(workflowId, body),
        onSuccess: (steps, { workflowId }) => {
            queryClient.setQueryData(queryKeys.workflows.allSteps(workflowId), steps);
            return Promise.all([
                queryClient.invalidateQueries({ queryKey: queryKeys.workflows.detail(workflowId), exact: true }),
                queryClient.invalidateQueries({ queryKey: queryKeys.workflows.stepPages(workflowId) }),
                queryClient.invalidateQueries({ queryKey: queryKeys.workflows.lists() }),
            ]);
        },
    });
}

export function useDeleteWorkflow() {
    const queryClient = useQueryClient();

    return useMutation({
        mutationFn: (workflowId: string) => deleteWorkflow(workflowId),
        onSuccess: (_, workflowId) => {
            queryClient.removeQueries({ queryKey: queryKeys.workflows.detail(workflowId) });
            return queryClient.invalidateQueries({ queryKey: queryKeys.workflows.lists() });
        },
    });
}

export function useStartExecution() {
    const queryClient = useQueryClient();

    return useMutation({
        mutationFn: ({ workflowId, body }: { workflowId: string; body?: StartExecution }) =>
            startExecution(workflowId, body),
        onSuccess: (execution) => {
            queryClient.setQueryData(queryKeys.executions.detail(execution.id), execution);
            return queryClient.invalidateQueries({
                queryKey: queryKeys.workflows.executionPages(execution.workflowId),
            });
        },
    });
}
