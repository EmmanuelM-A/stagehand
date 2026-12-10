/**
 * Defines the shape of a paginated response (Matches Spring's `Page<T>` object).
 */
export type Page<T> = {
    content: T[];
    page: {
        size: number;
        number: number; // current page, 0-indexed
        totalElements: number;
        totalPages: number;
    };
};

export type UserRole = "USER" | "ADMIN";

export type StepType = "VALIDATE" | "TRANSFORM" | "GENERATE_REPORT" | "NOTIFY";

export type RunStatus = "PENDING" | "RUNNING" | "COMPLETED" | "FAILED" | "CANCELLED";

export type JobStatus = RunStatus;

export interface ViewableUser {
    id: string;
    email: string;
    role: UserRole;
    createdAt: string;
}

export interface ViewableWorkflow {
    id: string;
    userId: string;
    name: string;
    createdAt: string;
    version: number;
}

export interface ViewableWorkflowStep {
    id: string;
    stepOrder: number;
    stepType: StepType;
    config: StepConfig;
}

export interface Execution {
    id: string;
    workflowId: string;
    status: RunStatus;
    startedAt: string | null;
    finishedAt: string | null;
    inputFileId: string | null;
    reportFileId: string | null;
}

export interface JobExecution {
    id: string;
    stepId: string;
    stepOrder: number;
    stepType: StepType;
    status: JobStatus;
    attemptCount: number;
    lastError: string | null;
    startedAt: string | null;
    finishedAt: string | null;
}

export interface ExecutionSnapshot {
    execution: Execution;
    jobs: JobExecution[];
}

export interface ExecutionEvent {
    executionId: string;
    jobExecutionId: string | null;
    stepId: string | null;
    jobStatus: JobStatus | null;
    runStatus: RunStatus | null;
}

export interface StoredFile {
    id: string;
    userId: string;
    originalFilename: string;
    contentType: string;
    uploadedAt: string;
}

export interface DownloadUrl {
    url: string;
    expiresAt: string;
}

export type ValidateConfig = { requiredColumns?: string[]; numericColumns?: string[]; maxRows?: number };

export type TransformOperation =
    | { op: "trim" }
    | { op: "renameColumn"; from: string; to: string }
    | { op: "filterRows"; column: string; equals: string }
    | { op: "selectColumns"; columns: string[] };

export type TransformConfig = { operations: TransformOperation[] };

export type ReportConfig = { groupBy?: string; sumColumns?: string[] };

export type NotifyConfig = { message?: string };

export type StepConfig = ValidateConfig | TransformConfig | ReportConfig | NotifyConfig;

/**
 * Spring `Pageable` query parameters. `page` is 0-indexed; `sort` takes the form "field,asc|desc".
 */
export type PageParams = {
    page?: number;
    size?: number;
    sort?: string;
};

export interface CreateWorkflowStep {
    stepType: StepType;
    config?: StepConfig;
}

export interface CreateWorkflow {
    name: string;
    steps: CreateWorkflowStep[];
}

export interface UpdateWorkflow {
    newName?: string;
    version: number;
}

/**
 * A step with an `id` keeps that existing step; a step without one is added.
 */
export interface ReplaceWorkflowStep {
    id?: string;
    stepType: StepType;
    config?: StepConfig;
}

export interface ReplaceWorkflowSteps {
    version: number;
    steps: ReplaceWorkflowStep[];
}

export interface StartExecution {
    fileId?: string;
}
