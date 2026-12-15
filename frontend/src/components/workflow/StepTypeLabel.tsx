import type { StepType } from "@/api/types.ts";

const LABELS: Record<StepType, string> = {
    VALIDATE: "Validate CSV",
    TRANSFORM: "Transform",
    GENERATE_REPORT: "Build report",
    NOTIFY: "Send email",
};

export default function StepTypeLabel({ stepType }: { stepType: StepType }) {
    return <>{LABELS[stepType]}</>;
}
