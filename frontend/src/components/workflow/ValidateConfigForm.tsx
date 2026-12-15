import type { ValidateConfig } from "@/api/types.ts";
import { Input } from "@/components/ui/input.tsx";
import ConfigField from "@/components/workflow/ConfigField.tsx";
import { withField } from "@/components/workflow/draft-step.ts";
import { type ConfigFormProps, fieldError } from "@/components/workflow/step-config-schemas.ts";
import TagInput from "@/components/workflow/TagInput.tsx";

export default function ValidateConfigForm({ config, onChange, errors }: ConfigFormProps<ValidateConfig>) {
    const requiredColumnsError = fieldError(errors, "requiredColumns");
    const numericColumnsError = fieldError(errors, "numericColumns");
    const maxRowsError = fieldError(errors, "maxRows");

    return (
        <div className="flex flex-col gap-4">
            <ConfigField id="validate-required-columns" label="Required columns" error={requiredColumnsError}>
                <TagInput
                    id="validate-required-columns"
                    value={config.requiredColumns ?? []}
                    onChange={columns => onChange(
                        withField(config, "requiredColumns", columns.length > 0 ? columns : undefined),
                    )}
                    placeholder="e.g. date, amount"
                    invalid={requiredColumnsError !== undefined}
                    describedBy={requiredColumnsError ? "validate-required-columns-error" : undefined}
                />
            </ConfigField>

            <ConfigField id="validate-numeric-columns" label="Numeric columns" error={numericColumnsError}>
                <TagInput
                    id="validate-numeric-columns"
                    value={config.numericColumns ?? []}
                    onChange={columns => onChange(
                        withField(config, "numericColumns", columns.length > 0 ? columns : undefined),
                    )}
                    placeholder="e.g. amount"
                    invalid={numericColumnsError !== undefined}
                    describedBy={numericColumnsError ? "validate-numeric-columns-error" : undefined}
                />
            </ConfigField>

            <ConfigField id="validate-max-rows" label="Max rows (optional)" error={maxRowsError}>
                <Input
                    id="validate-max-rows"
                    type="number"
                    min={1}
                    value={config.maxRows ?? ""}
                    onChange={event => onChange(
                        withField(config, "maxRows", event.target.value === "" ? undefined : Number(event.target.value)),
                    )}
                    aria-invalid={maxRowsError !== undefined}
                    aria-describedby={maxRowsError ? "validate-max-rows-error" : undefined}
                />
            </ConfigField>
        </div>
    );
}
