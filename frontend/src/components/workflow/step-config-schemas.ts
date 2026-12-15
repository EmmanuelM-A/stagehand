import { z } from "zod";
import type { StepConfig, StepType } from "@/api/types.ts";

/**
 * Error messages keyed by the field's path in the config, e.g. `operations.0.from`.
 */
export type ConfigErrors = Record<string, string>;

export interface ConfigFormProps<T extends StepConfig> {
    config: T;
    onChange: (config: T) => void;
    errors: ConfigErrors;
}

function notBlank(message: string) {
    return z.string().refine(value => value.trim() !== "", message);
}

const validateSchema = z.object({
    requiredColumns: z.array(notBlank("Required column names must not be blank")).optional(),
    numericColumns: z.array(notBlank("Numeric column names must not be blank")).optional(),
    maxRows: z.number()
        .int("Max rows must be a whole number")
        .positive("Max rows must be greater than 0")
        .optional(),
});

const operationSchema = z.discriminatedUnion("op", [
    z.object({ op: z.literal("trim") }),
    z.object({
        op: z.literal("renameColumn"),
        from: notBlank("The column to rename is required"),
        to: notBlank("The new column name is required"),
    }),
    z.object({
        op: z.literal("filterRows"),
        column: notBlank("The column to filter on is required"),
        equals: z.string(),
    }),
    z.object({
        op: z.literal("selectColumns"),
        columns: z.array(notBlank("Selected column names must not be blank"))
            .min(1, "At least one column must be selected"),
    }),
]);

const transformSchema = z.object({
    operations: z.array(operationSchema).min(1, "Transform steps must have at least one operation"),
});

const reportSchema = z.object({
    groupBy: notBlank("The group by column must not be blank").optional(),
    sumColumns: z.array(notBlank("Sum column names must not be blank")).optional(),
});

const notifySchema = z.object({
    message: z.string().max(1000, "The message must be 1000 characters or fewer").optional(),
});

const SCHEMAS: Record<StepType, z.ZodType> = {
    VALIDATE: validateSchema,
    TRANSFORM: transformSchema,
    GENERATE_REPORT: reportSchema,
    NOTIFY: notifySchema,
};

export function validateStepConfig(stepType: StepType, config: StepConfig): ConfigErrors {
    const result = SCHEMAS[stepType].safeParse(config);
    const errors: ConfigErrors = {};

    if (!result.success) {
        for (const issue of result.error.issues) {
            errors[issue.path.join(".")] ??= issue.message;
        }
    }

    return errors;
}

/**
 * The error for a field, or for one of its list entries (e.g. `requiredColumns.2` for `requiredColumns`).
 */
export function fieldError(errors: ConfigErrors, path: string): string | undefined {
    return errors[path] ?? Object.entries(errors).find(([key]) => key.startsWith(`${path}.`))?.[1];
}
