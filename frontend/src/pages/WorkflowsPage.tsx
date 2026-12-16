import { useEffect } from "react";
import { Link, useSearchParams } from "react-router";
import { WorkflowIcon } from "lucide-react";
import EmptyState from "@/components/common/EmptyState.tsx";
import ErrorAlert from "@/components/common/ErrorAlert.tsx";
import Pagination from "@/components/common/Pagination.tsx";
import { buttonVariants } from "@/components/ui/button.tsx";
import WorkflowTable from "@/components/workflow/WorkflowTable.tsx";
import { useWorkflows } from "@/hooks/useWorkflows.ts";
import TableSkeleton from "@/components/common/TableSkeleton.tsx";

const PAGE_SIZE = 10;

export default function WorkflowsPage() {
    const [searchParams, setSearchParams] = useSearchParams();
    const pageIndex = Math.max(0, (Number(searchParams.get("page")) || 1) - 1);

    const { data, error, isPending, refetch } = useWorkflows({
        page: pageIndex,
        size: PAGE_SIZE,
        sort: "createdAt,desc",
    });

    function setPage(page: number) {
        setSearchParams(page === 0 ? {} : { page: String(page + 1) });
    }

    useEffect(() => {
        if (data && data.content.length === 0 && data.page.number > 0) {
            setSearchParams(
                data.page.totalPages > 1 ? { page: String(data.page.totalPages) } : {},
                { replace: true },
            );
        }
    }, [data, setSearchParams]);

    return (
        <div className="flex flex-col gap-6">
            <div className="flex items-center justify-between gap-4">
                <h1 className="text-2xl font-semibold">Workflows</h1>
                <Link to="/workflows/new" className={buttonVariants()}>New workflow</Link>
            </div>

            {isPending && <TableSkeleton label="Loading workflows…" />}

            {error && <ErrorAlert error={error} onRetry={() => void refetch()} />}

            {data && data.page.totalElements === 0 && (
                <EmptyState
                    icon={WorkflowIcon}
                    message="No workflows yet"
                    action={
                        <Link to="/workflows/new" className={buttonVariants()}>Create your first workflow</Link>
                    }
                />
            )}

            {data && data.content.length > 0 && (
                <>
                    <WorkflowTable workflows={data.content} />
                    <Pagination page={data} onPageChange={setPage} />
                </>
            )}
        </div>
    );
}
