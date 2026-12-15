import type { ReactNode } from "react";
import { Label } from "@/components/ui/label.tsx";

interface ConfigFieldProps {
    id: string;
    label: string;
    error?: string;
    hint?: ReactNode;
    children: ReactNode;
}

/**
 * Label, input and error for one config field. The input should point `aria-describedby` at `${id}-error`.
 */
export default function ConfigField({ id, label, error, hint, children }: ConfigFieldProps) {
    return (
        <div className="flex flex-col gap-2">
            <Label htmlFor={id}>{label}</Label>
            {children}
            {hint}
            {error && <p id={`${id}-error`} className="text-sm text-destructive">{error}</p>}
        </div>
    );
}
