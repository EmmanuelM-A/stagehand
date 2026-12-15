import { Link } from "react-router";
import type { Execution } from "@/api/types.ts";
import RelativeTime from "@/components/common/RelativeTime.tsx";
import StatusBadge from "@/components/common/StatusBadge.tsx";
import { buttonVariants } from "@/components/ui/button.tsx";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table.tsx";
import { formatDuration } from "@/lib/dates.ts";

function duration({ startedAt, finishedAt }: Execution): string {
    if (!startedAt || !finishedAt) return "—";

    return formatDuration(new Date(finishedAt).getTime() - new Date(startedAt).getTime());
}

export default function RunTable({ runs }: { runs: Execution[] }) {
    return (
        <Table>
            <TableHeader>
                <TableRow>
                    <TableHead>Status</TableHead>
                    <TableHead>Started</TableHead>
                    <TableHead>Finished</TableHead>
                    <TableHead>Duration</TableHead>
                    <TableHead className="text-right">Actions</TableHead>
                </TableRow>
            </TableHeader>
            <TableBody>
                {runs.map(run => (
                    <TableRow key={run.id}>
                        <TableCell><StatusBadge status={run.status} /></TableCell>
                        <TableCell className="text-muted-foreground">
                            {run.startedAt ? <RelativeTime value={run.startedAt} /> : "—"}
                        </TableCell>
                        <TableCell className="text-muted-foreground">
                            {run.finishedAt ? <RelativeTime value={run.finishedAt} /> : "—"}
                        </TableCell>
                        <TableCell className="text-muted-foreground">{duration(run)}</TableCell>
                        <TableCell className="text-right">
                            <Link
                                to={`/runs/${run.id}`}
                                className={buttonVariants({ variant: "outline", size: "sm" })}
                            >
                                View
                            </Link>
                        </TableCell>
                    </TableRow>
                ))}
            </TableBody>
        </Table>
    );
}
