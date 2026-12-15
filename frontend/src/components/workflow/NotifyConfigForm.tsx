import type { NotifyConfig } from "@/api/types.ts";
import { Textarea } from "@/components/ui/textarea.tsx";
import ConfigField from "@/components/workflow/ConfigField.tsx";
import { withField } from "@/components/workflow/draft-step.ts";
import { type ConfigFormProps, fieldError } from "@/components/workflow/step-config-schemas.ts";
import { cn } from "cn";

const MAX_LENGTH = 1000;

export default function NotifyConfigForm({ config, onChange, errors }: ConfigFormProps<NotifyConfig>) {
    const messageError = fieldError(errors, "message");
    const length = config.message?.length ?? 0;

    return (
        <ConfigField
            id="notify-message"
            label="Message (optional)"
            error={messageError}
            hint={(
                <p
                    id="notify-message-count"
                    className={cn("text-right text-sm", length > MAX_LENGTH ? "text-destructive" : "text-muted-foreground")}
                >
                    {`${length} / ${MAX_LENGTH}`}
                </p>
            )}
        >
            <Textarea
                id="notify-message"
                value={config.message ?? ""}
                placeholder="Your monthly bank import has finished."
                onChange={event => onChange(
                    withField(config, "message", event.target.value === "" ? undefined : event.target.value),
                )}
                aria-invalid={messageError !== undefined}
                aria-describedby={messageError ? "notify-message-count notify-message-error" : "notify-message-count"}
            />
        </ConfigField>
    );
}
