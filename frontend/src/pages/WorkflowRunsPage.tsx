import { useEffect, useState } from "react";
import { Link, useParams, useSearchParams } from "react-router";
import { HistoryIcon } from "lucide-react";
import EmptyState from "@/components/common/EmptyState.tsx";
import ErrorAlert from "@/components/common/ErrorAlert.tsx";
import Pagination from "@/components/common/Pagination.tsx";
import RunTable from "@/components/run/RunTable.tsx";
import StartRunDialog from "@/components/run/StartRunDialog.tsx";
import { Button, buttonVariants } from "@/components/ui/button.tsx";
import { useWorkflow, useWorkflowExecutions } from "@/hooks/useWorkflows.ts";
import PageError from "@/components/common/PageError.tsx";
import TableSkeleton from "@/components/common/TableSkeleton.tsx";

const PAGE_SIZE = 10;

export default function WorkflowRunsPage() {
    const { id: workflowId = "" } = useParams();
    const [searchParams, setSearchParams] = useSearchParams();
    const pageIndex = Math.max(0, (Number(searchParams.get("page")) || 1) - 1);
    const [starting, setStarting] = useState(false);

    const workflow = useWorkflow(workflowId);
    const runs = useWorkflowExecutions(workflowId, { page: pageIndex, size: PAGE_SIZE });

    function setPage(page: number) {
        setSearchParams(page === 0 ? {} : { page: String(page + 1) });
    }

    useEffect(() => {
        if (runs.data && runs.data.content.length === 0 && runs.data.page.number > 0) {
            setSearchParams(
                runs.data.page.totalPages > 1 ? { page: String(runs.data.page.totalPages) } : {},
                { replace: true },
            );
        }
    }, [runs.data, setSearchParams]);

    if (workflow.error) {
        return (
            <PageError
                error={workflow.error}
                backTo="/workflows"
                backLabel="Back to workflows"
                onRetry={() => void workflow.refetch()}
            />
        );
    }

    return (
        <div className="flex flex-col gap-6">
            <div className="flex items-center justify-between gap-4">
                <div className="flex flex-col gap-1">
                    <p className="text-sm text-muted-foreground">Runs</p>
                    <h1 className="text-2xl font-semibold">{workflow.data?.name ?? "Loading…"}</h1>
                </div>
                <div className="flex gap-2">
                    <Link to={`/workflows/${workflowId}`} className={buttonVariants({ variant: "outline" })}>Edit</Link>
                    <Button onClick={() => setStarting(true)} disabled={!workflow.data}>Run</Button>
                </div>
            </div>

            {runs.isPending && <TableSkeleton label="Loading runs…" />}

            {runs.error && <ErrorAlert error={runs.error} onRetry={() => void runs.refetch()} />}

            {runs.data && runs.data.page.totalElements === 0 && (
                <EmptyState
                    icon={HistoryIcon}
                    message="No runs yet"
                    action={workflow.data && <Button onClick={() => setStarting(true)}>Start the first run</Button>}
                />
            )}

            {runs.data && runs.data.content.length > 0 && (
                <>
                    <RunTable runs={runs.data.content} />
                    <Pagination page={runs.data} onPageChange={setPage} />
                </>
            )}

            {starting && workflow.data && (
                <StartRunDialog workflow={workflow.data} onClose={() => setStarting(false)} />
            )}
        </div>
    );
}
