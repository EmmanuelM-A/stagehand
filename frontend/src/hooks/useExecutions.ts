import { useEffect } from "react";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
    cancelExecution,
    getExecution,
    listJobExecutions,
    retryExecution,
    streamExecution,
    TERMINAL_RUN_STATUSES,
} from "@/api/executions.ts";
import { queryKeys } from "@/api/queryKeys.ts";
import type { Execution, PageParams } from "@/api/types.ts";

export function useExecution(executionId: string) {
    return useQuery({
        queryKey: queryKeys.executions.detail(executionId),
        queryFn: () => getExecution(executionId),
    });
}

export function useJobExecutions(executionId: string, params?: PageParams) {
    return useQuery({
        queryKey: queryKeys.executions.jobs(executionId, params),
        queryFn: () => listJobExecutions(executionId, params),
        placeholderData: keepPreviousData,
    });
}

function useExecutionMutation(mutationFn: (executionId: string) => Promise<Execution>) {
    const queryClient = useQueryClient();

    return useMutation({
        mutationFn,
        onSuccess: (execution) => {
            queryClient.setQueryData(queryKeys.executions.detail(execution.id), execution);
            return Promise.all([
                queryClient.invalidateQueries({ queryKey: queryKeys.executions.jobPages(execution.id) }),
                queryClient.invalidateQueries({
                    queryKey: queryKeys.workflows.executionPages(execution.workflowId),
                }),
            ]);
        },
    });
}

export function useCancelExecution() {
    return useExecutionMutation(cancelExecution);
}

export function useRetryExecution() {
    return useExecutionMutation(retryExecution);
}

/**
 * Keeps the cached execution and its job list up to date while the component is mounted.
 */
export function useExecutionStream(executionId: string) {
    const queryClient = useQueryClient();

    useEffect(() => {
        const controller = new AbortController();
        const detailKey = queryKeys.executions.detail(executionId);
        const refetchJobs = () =>
            queryClient.invalidateQueries({ queryKey: queryKeys.executions.jobPages(executionId) });

        streamExecution(executionId, {
            onSnapshot: (snapshot) => {
                queryClient.setQueryData(detailKey, snapshot.execution);
                void refetchJobs();
            },
            onRun: (event) => {
                const runStatus = event.runStatus;
                if (runStatus === null) return;

                queryClient.setQueryData<Execution>(detailKey, old => old && { ...old, status: runStatus });

                if (TERMINAL_RUN_STATUSES.includes(runStatus)) {
                    void queryClient.invalidateQueries({ queryKey: detailKey });
                    void refetchJobs();
                }
            },
            onJob: () => {
                void refetchJobs();
            },
        }, controller.signal).catch((error: unknown) => {
            console.error("Execution stream stopped", error);
        });

        return () => controller.abort();
    }, [executionId, queryClient]);
}
