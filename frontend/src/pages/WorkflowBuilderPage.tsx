import { useState } from "react";
import { useNavigate } from "react-router";
import { ListOrderedIcon, PlusIcon } from "lucide-react";
import { toast } from "sonner";
import { z } from "zod";
import { ApiError } from "@/api/client.ts";
import type { StepType } from "@/api/types.ts";
import EmptyState from "@/components/common/EmptyState.tsx";
import ErrorAlert from "@/components/common/ErrorAlert.tsx";
import { Button } from "@/components/ui/button.tsx";
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu.tsx";
import { Input } from "@/components/ui/input.tsx";
import { Label } from "@/components/ui/label.tsx";
import { type DraftStep, needsInputFile, newDraftStep, STEP_TYPES } from "@/components/workflow/draft-step.ts";
import StepEditor from "@/components/workflow/StepEditor.tsx";
import StepList from "@/components/workflow/StepList.tsx";
import StepTypeLabel from "@/components/workflow/StepTypeLabel.tsx";
import { useCreateWorkflow } from "@/hooks/useWorkflows.ts";

const workflowSchema = z.object({
    name: z.string().trim().min(1, "Name is required").max(255, "Name must be 255 characters or fewer"),
    steps: z.array(z.unknown()).min(1, "Add at least one step"),
});

type FieldErrors = Partial<Record<keyof z.infer<typeof workflowSchema>, string>>;

/**
 * `index` is null while adding a new step, which joins the list only on Done.
 */
type EditingStep = { step: DraftStep; index: number | null };

export default function WorkflowBuilderPage() {
    const [name, setName] = useState("");
    const [steps, setSteps] = useState<DraftStep[]>([]);
    const [editing, setEditing] = useState<EditingStep | null>(null);
    const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
    const createWorkflow = useCreateWorkflow();
    const navigate = useNavigate();

    function addStep(stepType: StepType) {
        setEditing({ step: newDraftStep(stepType), index: null });
    }

    function moveStep(index: number, offset: -1 | 1) {
        setSteps((current) => {
            const next = [...current];
            [next[index], next[index + offset]] = [next[index + offset], next[index]];
            return next;
        });
    }

    function removeStep(index: number) {
        setSteps(current => current.filter((_, i) => i !== index));
    }

    function saveEditedStep(step: DraftStep) {
        const index = editing?.index ?? null;

        setSteps(current => (index === null ? [...current, step] : current.map((s, i) => (i === index ? step : s))));
        setEditing(null);
    }

    function handleSave() {
        const parsed = workflowSchema.safeParse({ name, steps });
        if (!parsed.success) {
            const errors = z.flattenError(parsed.error).fieldErrors;
            setFieldErrors({ name: errors.name?.[0], steps: errors.steps?.[0] });
            return;
        }

        setFieldErrors({});
        createWorkflow.mutate(
            { name: parsed.data.name, steps: steps.map(({ stepType, config }) => ({ stepType, config })) },
            {
                onSuccess: (workflow) => {
                    toast.success("Workflow saved");
                    void navigate(`/workflows/${workflow.id}`);
                },
                onError: (error) => {
                    if (error instanceof ApiError) setFieldErrors({ name: error.details?.name });
                },
            },
        );
    }

    return (
        <div className="flex flex-col gap-6">
            <div className="flex items-center justify-between gap-4">
                <h1 className="text-2xl font-semibold">New workflow</h1>
                <Button onClick={handleSave} disabled={createWorkflow.isPending}>
                    {createWorkflow.isPending ? "Saving…" : "Save workflow"}
                </Button>
            </div>

            {createWorkflow.error && <ErrorAlert error={createWorkflow.error} />}

            <div className="flex max-w-md flex-col gap-2">
                <Label htmlFor="workflow-name">Name</Label>
                <Input
                    id="workflow-name"
                    value={name}
                    onChange={event => setName(event.target.value)}
                    aria-invalid={fieldErrors.name !== undefined}
                    aria-describedby={fieldErrors.name ? "workflow-name-error" : undefined}
                />
                {fieldErrors.name && (
                    <p id="workflow-name-error" className="text-sm text-destructive">{fieldErrors.name}</p>
                )}
            </div>

            <section className="flex flex-col gap-3">
                <div className="flex items-center justify-between gap-4">
                    <h2 className="text-lg font-semibold">Steps</h2>
                    <DropdownMenu>
                        <DropdownMenuTrigger render={<Button variant="outline" />}>
                            <PlusIcon />
                            Add step
                        </DropdownMenuTrigger>
                        <DropdownMenuContent align="end" className="w-40">
                            {STEP_TYPES.map(stepType => (
                                <DropdownMenuItem key={stepType} onClick={() => addStep(stepType)}>
                                    <StepTypeLabel stepType={stepType} />
                                </DropdownMenuItem>
                            ))}
                        </DropdownMenuContent>
                    </DropdownMenu>
                </div>

                {steps.length === 0 && (
                    <EmptyState icon={ListOrderedIcon} message="No steps yet. Add one to get started." />
                )}

                {steps.length > 0 && (
                    <StepList
                        steps={steps}
                        onEdit={index => setEditing({ step: steps[index], index })}
                        onMove={moveStep}
                        onRemove={removeStep}
                    />
                )}

                {fieldErrors.steps && <p className="text-sm text-destructive">{fieldErrors.steps}</p>}

                {steps.length > 0 && (
                    <p className="text-sm text-muted-foreground">
                        {needsInputFile(steps)
                            ? "Runs of this workflow will ask for a CSV file."
                            : "This workflow has no data steps, so runs won't need a file."}
                    </p>
                )}
            </section>

            {editing && (
                <StepEditor
                    key={editing.step.key}
                    step={editing.step}
                    onDone={saveEditedStep}
                    onCancel={() => setEditing(null)}
                />
            )}
        </div>
    );
}
