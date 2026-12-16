import { ArrowDownIcon, ArrowUpIcon, Trash2Icon } from "lucide-react";
import { Button } from "@/components/ui/button.tsx";
import { type DraftStep, summarizeStep } from "@/components/workflow/draft-step.ts";
import StepTypeLabel from "@/components/workflow/StepTypeLabel.tsx";

interface StepListProps {
    steps: DraftStep[];
    onEdit: (index: number) => void;
    onMove: (index: number, offset: -1 | 1) => void;
    onRemove: (index: number) => void;
}

export default function StepList({ steps, onEdit, onMove, onRemove }: StepListProps) {
    return (
        <ol className="flex flex-col gap-2">
            {steps.map((step, index) => (
                <li key={step.key} className="flex items-center gap-2 rounded-lg border p-2">
                    <button
                        type="button"
                        onClick={() => onEdit(index)}
                        className="flex flex-1 items-center gap-3 rounded-md p-2 text-left outline-none hover:bg-muted focus-visible:ring-3 focus-visible:ring-ring/50"
                    >
                        <span className="flex size-7 shrink-0 items-center justify-center rounded-full bg-muted text-sm font-medium">
                            {index + 1}
                        </span>
                        <span className="flex flex-col">
                            <span className="font-medium"><StepTypeLabel stepType={step.stepType} /></span>
                            <span className="text-sm text-muted-foreground">{summarizeStep(step)}</span>
                        </span>
                    </button>

                    <div className="flex gap-1">
                        <Button
                            variant="ghost"
                            size="icon-sm"
                            aria-label={`Move step ${index + 1} up`}
                            disabled={index === 0}
                            onClick={() => onMove(index, -1)}
                        >
                            <ArrowUpIcon />
                        </Button>
                        <Button
                            variant="ghost"
                            size="icon-sm"
                            aria-label={`Move step ${index + 1} down`}
                            disabled={index === steps.length - 1}
                            onClick={() => onMove(index, 1)}
                        >
                            <ArrowDownIcon />
                        </Button>
                        <Button
                            variant="ghost"
                            size="icon-sm"
                            aria-label={`Remove step ${index + 1}`}
                            onClick={() => onRemove(index)}
                        >
                            <Trash2Icon />
                        </Button>
                    </div>
                </li>
            ))}
        </ol>
    );
}
