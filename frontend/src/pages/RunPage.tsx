import { useState } from "react";
import { useParams, useSearchParams } from "react-router";
import { toast } from "sonner";
import { ApiError } from "@/api/client.ts";
import { TERMINAL_RUN_STATUSES } from "@/api/executions.ts";
import ConfirmDialog from "@/components/common/ConfirmDialog.tsx";
import ErrorAlert from "@/components/common/ErrorAlert.tsx";
import Pagination from "@/components/common/Pagination.tsx";
import RelativeTime from "@/components/common/RelativeTime.tsx";
import StatusBadge from "@/components/common/StatusBadge.tsx";
import ConnectionIndicator from "@/components/run/ConnectionIndicator.tsx";
import CopyRunId from "@/components/run/CopyRunId.tsx";
import JobTimeline from "@/components/run/JobTimeline.tsx";
import RunInputFile from "@/components/run/RunInputFile.tsx";
import RunWorkflowName from "@/components/run/RunWorkflowName.tsx";
import StartNewRunButton from "@/components/run/StartNewRunButton.tsx";
import { Button } from "@/components/ui/button.tsx";
import {
    useCancelExecution,
    useExecution,
    useExecutionStream,
    useJobExecutions,
    useRetryExecution,
} from "@/hooks/useExecutions.ts";
import { useDownloadUrl } from "@/hooks/useFiles.ts";
import PageError from "@/components/common/PageError.tsx";
import TableSkeleton from "@/components/common/TableSkeleton.tsx";
import { Spinner } from "@/components/ui/spinner.tsx";

const PAGE_SIZE = 10;

function isConflict(error: unknown): boolean {
    return error instanceof ApiError && error.status === 409;
}

export default function RunPage() {
    const { id: executionId = "" } = useParams();
    const [searchParams, setSearchParams] = useSearchParams();
    const pageIndex = Math.max(0, (Number(searchParams.get("page")) || 1) - 1);
    const [confirmingCancel, setConfirmingCancel] = useState(false);

    const execution = useExecution(executionId);
    const jobs = useJobExecutions(executionId, { page: pageIndex, size: PAGE_SIZE });
    const stream = useExecutionStream(executionId);
    const cancelExecution = useCancelExecution();
    const retryExecution = useRetryExecution();
    const downloadUrl = useDownloadUrl();

    function setPage(page: number) {
        setSearchParams(page === 0 ? {} : { page: String(page + 1) });
    }

    function handleCancel() {
        cancelExecution.mutate(executionId, {
            onSuccess: () => toast.success("Run cancelled"),
            onError: (error) => {
                if (!isConflict(error)) return;
                void execution.refetch();
                void jobs.refetch();
            },
            onSettled: () => setConfirmingCancel(false),
        });
    }

    function handleRetry() {
        retryExecution.mutate(executionId, {
            onSuccess: () => {
                toast.success("Retrying from the failed step");
                stream.reconnect();
            },
        });
    }

    function handleDownloadReport(reportFileId: string) {
        downloadUrl.mutate(reportFileId, {
            onSuccess: ({ url }) => window.location.assign(url),
            onError: error => toast.error(
                error instanceof ApiError ? error.message : "Something went wrong. Please try again.",
            ),
        });
    }

    if (execution.error) {
        return (
            <PageError
                error={execution.error}
                backTo="/workflows"
                backLabel="Back to workflows"
                onRetry={() => void execution.refetch()}
            />
        );
    }
    if (!execution.data) return <p className="text-sm text-muted-foreground">Loading run…</p>;

    const run = execution.data;
    const reportFileId = run.reportFileId;
    const active = !TERMINAL_RUN_STATUSES.includes(run.status);

    return (
        <div className="flex flex-col gap-6">
            <div className="flex flex-wrap items-start justify-between gap-4">
                <div className="flex flex-col gap-1">
                    <p className="text-sm text-muted-foreground">Run</p>
                    <h1 className="text-2xl font-semibold"><RunWorkflowName workflowId={run.workflowId} /></h1>
                    <div className="flex items-center gap-3">
                        <StatusBadge status={run.status} />
                        <ConnectionIndicator status={stream.status} />
                    </div>
                </div>
                <div className="flex gap-2">
                    {active && (
                        <Button variant="outline" onClick={() => setConfirmingCancel(true)}>Cancel run</Button>
                    )}
                    {run.status === "FAILED" && (
                        <Button onClick={handleRetry} disabled={retryExecution.isPending}>
                            {retryExecution.isPending && <Spinner aria-hidden />}
                            {retryExecution.isPending ? "Retrying…" : "Retry from failed step"}
                        </Button>
                    )}
                    {reportFileId && (
                        <Button
                            variant="outline"
                            disabled={downloadUrl.isPending}
                            onClick={() => handleDownloadReport(reportFileId)}
                        >
                            {downloadUrl.isPending && <Spinner aria-hidden />}
                            {downloadUrl.isPending ? "Preparing…" : "Download report"}
                        </Button>
                    )}
                </div>
            </div>

            <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-1 text-sm">
                <dt className="text-muted-foreground">Started</dt>
                <dd>{run.startedAt ? <RelativeTime value={run.startedAt} /> : "—"}</dd>
                <dt className="text-muted-foreground">Finished</dt>
                <dd>{run.finishedAt ? <RelativeTime value={run.finishedAt} /> : "—"}</dd>
                <dt className="text-muted-foreground">Input file</dt>
                <dd>{run.inputFileId ? <RunInputFile fileId={run.inputFileId} /> : "None"}</dd>
            </dl>

            {stream.error && <ErrorAlert error={stream.error} onRetry={stream.reconnect} />}

            {cancelExecution.error && <ErrorAlert error={cancelExecution.error} />}

            {retryExecution.error && (
                <div className="flex flex-col gap-2">
                    <ErrorAlert error={retryExecution.error} />
                    {isConflict(retryExecution.error) && (
                        <div>
                            <StartNewRunButton workflowId={run.workflowId} />
                        </div>
                    )}
                </div>
            )}

            <section className="flex flex-col gap-3">
                <h2 className="text-lg font-semibold">Steps</h2>
                {jobs.isPending && <TableSkeleton label="Loading steps…" rows={3} />}
                {jobs.error && <ErrorAlert error={jobs.error} onRetry={() => void jobs.refetch()} />}
                {jobs.data && (
                    <>
                        <JobTimeline jobs={jobs.data.content} />
                        <Pagination page={jobs.data} onPageChange={setPage} />
                    </>
                )}
            </section>

            <CopyRunId runId={run.id} />

            <ConfirmDialog
                open={confirmingCancel}
                onOpenChange={setConfirmingCancel}
                title="Cancel this run?"
                description="Steps that haven't finished won't run. You can't resume a cancelled run."
                confirmLabel="Cancel run"
                onConfirm={handleCancel}
                destructive
                pending={cancelExecution.isPending}
            />
        </div>
    );
}
