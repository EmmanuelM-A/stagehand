import { Link } from "react-router";
import { CircleAlertIcon } from "lucide-react";
import { TERMINAL_RUN_STATUSES } from "@/api/executions.ts";
import { Alert, AlertDescription } from "@/components/ui/alert.tsx";
import { useWorkflowExecutions } from "@/hooks/useWorkflows.ts";

const RUNS_PAGE_SIZE = 10;

/**
 * The gateway's conflict doesn't name the active run, so this links to the newest PENDING or RUNNING one,
 * or to the runs page when none is on the first page.
 */
export default function ActiveRunAlert({ workflowId }: { workflowId: string }) {
    const runs = useWorkflowExecutions(workflowId, { page: 0, size: RUNS_PAGE_SIZE });
    const activeRun = runs.data?.content.find(run => !TERMINAL_RUN_STATUSES.includes(run.status));

    return (
        <Alert variant="destructive">
            <CircleAlertIcon />
            <AlertDescription>
                <p>
                    {"This workflow has a run in progress, so its steps can't be changed until it finishes. "}
                    {activeRun
                        ? <Link to={`/runs/${activeRun.id}`} className="underline">View the run</Link>
                        : <Link to={`/workflows/${workflowId}/runs`} className="underline">View its runs</Link>}
                </p>
            </AlertDescription>
        </Alert>
    );
}
