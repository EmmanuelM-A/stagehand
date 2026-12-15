import { useState } from "react";
import { Button } from "@/components/ui/button.tsx";
import {
    Dialog,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogTitle,
} from "@/components/ui/dialog.tsx";
import type { DraftStep } from "@/components/workflow/draft-step.ts";
import StepTypeLabel from "@/components/workflow/StepTypeLabel.tsx";

interface StepEditorProps {
    step: DraftStep;
    onDone: (step: DraftStep) => void;
    onCancel: () => void;
}

function ConfigForm({ step }: { step: DraftStep }) {
    switch (step.stepType) {
        case "VALIDATE":
            return <p className="text-muted-foreground">Validate settings come in section 7B.</p>;
        case "TRANSFORM":
            return <p className="text-muted-foreground">Transform settings come in section 7B.</p>;
        case "GENERATE_REPORT":
            return <p className="text-muted-foreground">Report settings come in section 7B.</p>;
        case "NOTIFY":
            return <p className="text-muted-foreground">Email settings come in section 7B.</p>;
    }
}

/**
 * Edits a copy of `step` and only hands it back on Done, so Cancel discards every change.
 */
export default function StepEditor({ step, onDone, onCancel }: StepEditorProps) {
    const [draft] = useState(step);

    return (
        <Dialog
            open
            onOpenChange={(open) => {
                if (!open) onCancel();
            }}
        >
            <DialogContent>
                <DialogHeader>
                    <DialogTitle><StepTypeLabel stepType={draft.stepType} /></DialogTitle>
                </DialogHeader>

                <ConfigForm step={draft} />

                <DialogFooter>
                    <Button variant="outline" onClick={onCancel}>Cancel</Button>
                    <Button onClick={() => onDone(draft)}>Done</Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
