import { useState } from "react";
import { Link } from "react-router";
import { toast } from "sonner";
import { ApiError } from "@/api/client.ts";
import type { ViewableWorkflow } from "@/api/types.ts";
import ConfirmDialog from "@/components/common/ConfirmDialog.tsx";
import RelativeTime from "@/components/common/RelativeTime.tsx";
import StartRunDialog from "@/components/run/StartRunDialog.tsx";
import { Button, buttonVariants } from "@/components/ui/button.tsx";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table.tsx";
import { useDeleteWorkflow } from "@/hooks/useWorkflows.ts";

export default function WorkflowTable({ workflows }: { workflows: ViewableWorkflow[] }) {
    const deleteWorkflow = useDeleteWorkflow();
    const [workflowToDelete, setWorkflowToDelete] = useState<ViewableWorkflow | null>(null);
    const [workflowToRun, setWorkflowToRun] = useState<ViewableWorkflow | null>(null);

    function handleDelete() {
        if (!workflowToDelete) return;

        deleteWorkflow.mutate(workflowToDelete.id, {
            onSuccess: () => toast.success("Workflow deleted"),
            onError: error => toast.error(
                error instanceof ApiError ? error.message : "Something went wrong. Please try again.",
            ),
            onSettled: () => setWorkflowToDelete(null),
        });
    }

    return (
        <>
            <Table>
                <TableHeader>
                    <TableRow>
                        <TableHead>Name</TableHead>
                        <TableHead>Created</TableHead>
                        <TableHead className="text-right">Actions</TableHead>
                    </TableRow>
                </TableHeader>
                <TableBody>
                    {workflows.map(workflow => (
                        <TableRow key={workflow.id}>
                            <TableCell className="font-medium">{workflow.name}</TableCell>
                            <TableCell className="text-muted-foreground">
                                <RelativeTime value={workflow.createdAt} />
                            </TableCell>
                            <TableCell>
                                <div className="flex justify-end gap-2">
                                    <Button size="sm" onClick={() => setWorkflowToRun(workflow)}>Run now</Button>
                                    <Link
                                        to={`/workflows/${workflow.id}`}
                                        className={buttonVariants({ variant: "outline", size: "sm" })}
                                    >
                                        Open
                                    </Link>
                                    <Link
                                        to={`/workflows/${workflow.id}/runs`}
                                        className={buttonVariants({ variant: "outline", size: "sm" })}
                                    >
                                        Runs
                                    </Link>
                                    <Button variant="destructive" size="sm" onClick={() => setWorkflowToDelete(workflow)}>
                                        Delete
                                    </Button>
                                </div>
                            </TableCell>
                        </TableRow>
                    ))}
                </TableBody>
            </Table>

            <ConfirmDialog
                open={workflowToDelete !== null}
                onOpenChange={(open) => {
                    if (!open) setWorkflowToDelete(null);
                }}
                title="Delete workflow?"
                description={`"${workflowToDelete?.name ?? ""}" will be deleted. This can't be undone.`}
                confirmLabel="Delete"
                onConfirm={handleDelete}
                destructive
                pending={deleteWorkflow.isPending}
            />

            {workflowToRun && <StartRunDialog workflow={workflowToRun} onClose={() => setWorkflowToRun(null)} />}
        </>
    );
}
