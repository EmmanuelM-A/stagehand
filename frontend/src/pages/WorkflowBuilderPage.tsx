import { useState } from "react";
import { ListOrderedIcon, PlusIcon } from "lucide-react";
import type { StepType } from "@/api/types.ts";
import EmptyState from "@/components/common/EmptyState.tsx";
import { Button } from "@/components/ui/button.tsx";
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu.tsx";
import { Input } from "@/components/ui/input.tsx";
import { Label } from "@/components/ui/label.tsx";
import { type DraftStep, newDraftStep, STEP_TYPES } from "@/components/workflow/draft-step.ts";
import StepEditor from "@/components/workflow/StepEditor.tsx";
import StepList from "@/components/workflow/StepList.tsx";
import StepTypeLabel from "@/components/workflow/StepTypeLabel.tsx";

/**
 * `index` is null while adding a new step, which joins the list only on Done.
 */
type EditingStep = { step: DraftStep; index: number | null };

export default function WorkflowBuilderPage() {
    const [name, setName] = useState("");
    const [steps, setSteps] = useState<DraftStep[]>([]);
    const [editing, setEditing] = useState<EditingStep | null>(null);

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

    return (
        <div className="flex flex-col gap-6">
            <h1 className="text-2xl font-semibold">New workflow</h1>

            <div className="flex max-w-md flex-col gap-2">
                <Label htmlFor="workflow-name">Name</Label>
                <Input id="workflow-name" value={name} onChange={event => setName(event.target.value)} />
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
