import type {
    NotifyConfig,
    ReplaceWorkflowStep,
    ReportConfig,
    StepConfig,
    StepType,
    TransformConfig,
    ValidateConfig,
    ViewableWorkflowStep,
} from "@/api/types.ts";

/**
 * A step being edited in the builder. `key` is client-only, so React can track the step while it moves.
 * `id` is set on steps that already exist on the backend, so saving keeps them instead of adding new ones.
 */
export interface DraftStep extends ReplaceWorkflowStep {
    key: string;
    config: StepConfig;
}

export const STEP_TYPES: StepType[] = ["VALIDATE", "TRANSFORM", "GENERATE_REPORT", "NOTIFY"];

const DATA_STEP_TYPES: StepType[] = ["VALIDATE", "TRANSFORM", "GENERATE_REPORT"];

export function needsInputFile(steps: { stepType: StepType }[]): boolean {
    return steps.some(step => DATA_STEP_TYPES.includes(step.stepType));
}

export function newDraftStep(stepType: StepType): DraftStep {
    return {
        key: crypto.randomUUID(),
        stepType,
        config: stepType === "TRANSFORM" ? { operations: [] } : {},
    };
}

export function draftStepFrom({ id, stepType, config }: ViewableWorkflowStep): DraftStep {
    return { key: id, id, stepType, config };
}

export function sameSteps(a: DraftStep[], b: DraftStep[]): boolean {
    const comparable = (steps: DraftStep[]) =>
        JSON.stringify(steps.map(({ id, stepType, config }) => ({ id, stepType, config })));

    return comparable(a) === comparable(b);
}

/**
 * Sets an optional config field, or removes it when `value` is undefined, so empty fields aren't sent.
 */
export function withField<T extends object, K extends keyof T>(config: T, key: K, value: T[K] | undefined): T {
    const next = { ...config };

    if (value === undefined) {
        delete next[key];
    } else {
        next[key] = value;
    }

    return next;
}

function count(n: number, noun: string): string {
    return `${n} ${noun}${n === 1 ? "" : "s"}`;
}

function summarizeValidate({ requiredColumns = [], numericColumns = [], maxRows }: ValidateConfig): string {
    const parts = [
        requiredColumns.length > 0 && count(requiredColumns.length, "required column"),
        numericColumns.length > 0 && count(numericColumns.length, "numeric column"),
        maxRows !== undefined && `at most ${count(maxRows, "row")}`,
    ].filter(Boolean);

    return parts.length > 0 ? parts.join(", ") : "Checks the CSV is well formed";
}

function summarizeTransform({ operations = [] }: TransformConfig): string {
    return operations.length > 0 ? count(operations.length, "operation") : "No operations yet";
}

function summarizeReport({ groupBy, sumColumns = [] }: ReportConfig): string {
    const grouping = groupBy ? `Grouped by ${groupBy}` : "One summary row";

    return sumColumns.length > 0 ? `${grouping}, summing ${count(sumColumns.length, "column")}` : grouping;
}

function summarizeNotify({ message }: NotifyConfig): string {
    return message ? `"${message}"` : "Default message";
}

export function summarizeStep(step: DraftStep): string {
    switch (step.stepType) {
        case "VALIDATE":
            return summarizeValidate(step.config as ValidateConfig);
        case "TRANSFORM":
            return summarizeTransform(step.config as TransformConfig);
        case "GENERATE_REPORT":
            return summarizeReport(step.config as ReportConfig);
        case "NOTIFY":
            return summarizeNotify(step.config as NotifyConfig);
    }
}
