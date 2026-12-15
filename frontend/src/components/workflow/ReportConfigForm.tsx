import type { ReportConfig } from "@/api/types.ts";
import { Input } from "@/components/ui/input.tsx";
import ConfigField from "@/components/workflow/ConfigField.tsx";
import { withField } from "@/components/workflow/draft-step.ts";
import { type ConfigFormProps, fieldError } from "@/components/workflow/step-config-schemas.ts";
import TagInput from "@/components/workflow/TagInput.tsx";

export default function ReportConfigForm({ config, onChange, errors }: ConfigFormProps<ReportConfig>) {
    const groupByError = fieldError(errors, "groupBy");
    const sumColumnsError = fieldError(errors, "sumColumns");

    return (
        <div className="flex flex-col gap-4">
            <ConfigField id="report-group-by" label="Group by (optional)" error={groupByError}>
                <Input
                    id="report-group-by"
                    value={config.groupBy ?? ""}
                    placeholder="e.g. category"
                    onChange={event => onChange(
                        withField(config, "groupBy", event.target.value === "" ? undefined : event.target.value),
                    )}
                    aria-invalid={groupByError !== undefined}
                    aria-describedby={groupByError ? "report-group-by-error" : undefined}
                />
            </ConfigField>

            <ConfigField id="report-sum-columns" label="Sum columns" error={sumColumnsError}>
                <TagInput
                    id="report-sum-columns"
                    value={config.sumColumns ?? []}
                    onChange={columns => onChange(
                        withField(config, "sumColumns", columns.length > 0 ? columns : undefined),
                    )}
                    placeholder="e.g. amount"
                    invalid={sumColumnsError !== undefined}
                    describedBy={sumColumnsError ? "report-sum-columns-error" : undefined}
                />
            </ConfigField>
        </div>
    );
}
