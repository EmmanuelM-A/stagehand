import { useState } from "react";
import type { NotifyConfig, ReportConfig, StepConfig, StepType, TransformConfig, ValidateConfig } from "@/api/types.ts";
import { Button } from "@/components/ui/button.tsx";
import {
    Dialog,
    DialogContent,
    DialogDescription,
    DialogFooter,
    DialogHeader,
    DialogTitle,
} from "@/components/ui/dialog.tsx";
import type { DraftStep } from "@/components/workflow/draft-step.ts";
import NotifyConfigForm from "@/components/workflow/NotifyConfigForm.tsx";
import ReportConfigForm from "@/components/workflow/ReportConfigForm.tsx";
import { type ConfigErrors, validateStepConfig } from "@/components/workflow/step-config-schemas.ts";
import StepTypeLabel from "@/components/workflow/StepTypeLabel.tsx";
import TransformConfigForm from "@/components/workflow/TransformConfigForm.tsx";
import ValidateConfigForm from "@/components/workflow/ValidateConfigForm.tsx";

const HELP_TEXT: Record<StepType, string> = {
    VALIDATE: "Checks the CSV is well formed, has these columns and stays under the row limit. It doesn't change the data.",
    TRANSFORM: "Operations run top to bottom, and later steps read this step's output.",
    GENERATE_REPORT: "Builds a downloadable summary CSV with a row count and these column sums, one row per group.",
    NOTIFY: "Emails you when the run reaches this step. Put it last to get an email when the run completes.",
};

interface StepEditorProps {
    step: DraftStep;
    onDone: (step: DraftStep) => void;
    onCancel: () => void;
}

interface ConfigFormProps {
    step: DraftStep;
    onChange: (config: StepConfig) => void;
    errors: ConfigErrors;
}

function ConfigForm({ step, onChange, errors }: ConfigFormProps) {
    switch (step.stepType) {
        case "VALIDATE":
            return <ValidateConfigForm config={step.config as ValidateConfig} onChange={onChange} errors={errors} />;
        case "TRANSFORM":
            return <TransformConfigForm config={step.config as TransformConfig} onChange={onChange} errors={errors} />;
        case "GENERATE_REPORT":
            return <ReportConfigForm config={step.config as ReportConfig} onChange={onChange} errors={errors} />;
        case "NOTIFY":
            return <NotifyConfigForm config={step.config as NotifyConfig} onChange={onChange} errors={errors} />;
    }
}

/**
 * Edits a copy of `step` and only hands it back on Done, so Cancel discards every change.
 * Errors show from the first Done attempt, then update as the user types.
 */
export default function StepEditor({ step, onDone, onCancel }: StepEditorProps) {
    const [draft, setDraft] = useState(step);
    const [errors, setErrors] = useState<ConfigErrors | null>(null);

    function handleChange(config: StepConfig) {
        setDraft({ ...draft, config });
        if (errors !== null) setErrors(validateStepConfig(draft.stepType, config));
    }

    function handleDone() {
        const found = validateStepConfig(draft.stepType, draft.config);

        if (Object.keys(found).length > 0) {
            setErrors(found);
            return;
        }

        onDone(draft);
    }

    return (
        <Dialog
            open
            onOpenChange={(open) => {
                if (!open) onCancel();
            }}
        >
            <DialogContent className="max-h-[85svh] overflow-y-auto sm:max-w-lg">
                <DialogHeader>
                    <DialogTitle><StepTypeLabel stepType={draft.stepType} /></DialogTitle>
                    <DialogDescription>{HELP_TEXT[draft.stepType]}</DialogDescription>
                </DialogHeader>

                <ConfigForm step={draft} onChange={handleChange} errors={errors ?? {}} />

                <DialogFooter>
                    <Button variant="outline" onClick={onCancel}>Cancel</Button>
                    <Button onClick={handleDone}>Done</Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
