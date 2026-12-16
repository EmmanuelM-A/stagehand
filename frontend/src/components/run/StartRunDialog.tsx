import { useState } from "react";
import { useNavigate } from "react-router";
import { toast } from "sonner";
import type { ViewableWorkflow } from "@/api/types.ts";
import ErrorAlert from "@/components/common/ErrorAlert.tsx";
import FilePicker from "@/components/files/FilePicker.tsx";
import FileUpload from "@/components/files/FileUpload.tsx";
import { Button } from "@/components/ui/button.tsx";
import {
    Dialog,
    DialogContent,
    DialogDescription,
    DialogFooter,
    DialogHeader,
    DialogTitle,
} from "@/components/ui/dialog.tsx";
import { needsInputFile } from "@/components/workflow/draft-step.ts";
import { useAllWorkflowSteps, useStartExecution } from "@/hooks/useWorkflows.ts";
import { Spinner } from "@/components/ui/spinner.tsx";

interface StartRunDialogProps {
    workflow: Pick<ViewableWorkflow, "id" | "name">;
    onClose: () => void;
}

/**
 * Asks for a CSV only when the workflow has a data step; otherwise starting is just a confirm.
 */
export default function StartRunDialog({ workflow, onClose }: StartRunDialogProps) {
    const steps = useAllWorkflowSteps(workflow.id);
    const startExecution = useStartExecution();
    const navigate = useNavigate();
    const [fileId, setFileId] = useState<string | null>(null);

    const needsFile = steps.data ? needsInputFile(steps.data) : null;
    const canStart = needsFile === false || (needsFile === true && fileId !== null);

    function handleStart() {
        startExecution.mutate(
            { workflowId: workflow.id, body: needsFile && fileId ? { fileId } : undefined },
            {
                onSuccess: (execution) => {
                    toast.success("Run started");
                    void navigate(`/runs/${execution.id}`);
                },
            },
        );
    }

    return (
        <Dialog
            open
            onOpenChange={(open) => {
                if (!open) onClose();
            }}
        >
            <DialogContent className="max-h-[85svh] overflow-y-auto sm:max-w-lg">
                <DialogHeader>
                    <DialogTitle>{`Run ${workflow.name}`}</DialogTitle>
                    {needsFile !== null && (
                        <DialogDescription>
                            {needsFile
                                ? "Pick the CSV this run should process, or upload a new one."
                                : "This workflow has no data steps, so it runs without a file."}
                        </DialogDescription>
                    )}
                </DialogHeader>

                {steps.isPending && <p className="text-sm text-muted-foreground">Checking the workflow's steps…</p>}

                {steps.error && <ErrorAlert error={steps.error} onRetry={() => void steps.refetch()} />}

                {needsFile && (
                    <div className="flex flex-col gap-4">
                        <FilePicker selectedId={fileId} onSelect={setFileId} />
                        <FileUpload onUploaded={file => setFileId(file.id)} />
                    </div>
                )}

                {startExecution.error && <ErrorAlert error={startExecution.error} />}

                <DialogFooter>
                    <Button variant="outline" onClick={onClose} disabled={startExecution.isPending}>Cancel</Button>
                    <Button onClick={handleStart} disabled={!canStart || startExecution.isPending}>
                        {startExecution.isPending && <Spinner aria-hidden />}
                        {startExecution.isPending ? "Starting…" : "Start run"}
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
