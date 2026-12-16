import type { JobExecution } from "@/api/types.ts";
import StatusBadge from "@/components/common/StatusBadge.tsx";
import StepTypeLabel from "@/components/workflow/StepTypeLabel.tsx";
import { formatElapsed } from "@/lib/dates.ts";

/**
 * Labels come from each job's own step type and order, so jobs of archived steps still read correctly.
 */
export default function JobTimeline({ jobs }: { jobs: JobExecution[] }) {
    return (
        <ol className="flex flex-col gap-2">
            {jobs.map(job => (
                <li key={job.id} className="flex flex-col gap-2 rounded-lg border p-4">
                    <div className="flex flex-wrap items-center gap-x-4 gap-y-1">
                        <span className="text-sm text-muted-foreground">{`Step ${job.stepOrder + 1}`}</span>
                        <span className="font-medium"><StepTypeLabel stepType={job.stepType} /></span>
                        <StatusBadge status={job.status} />
                        <span className="text-sm text-muted-foreground">
                            {job.attemptCount === 1 ? "1 attempt" : `${job.attemptCount} attempts`}
                        </span>
                        <span className="text-sm text-muted-foreground">
                            {formatElapsed(job.startedAt, job.finishedAt)}
                        </span>
                    </div>
                    {job.lastError && (
                        <details open={job.status === "FAILED"} className="text-sm">
                            <summary className="cursor-pointer text-muted-foreground">Last error</summary>
                            <pre className="mt-2 whitespace-pre-wrap break-words rounded-md bg-muted p-3 text-red-700">
                                {job.lastError}
                            </pre>
                        </details>
                    )}
                </li>
            ))}
        </ol>
    );
}
