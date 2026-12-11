import { cn } from "cn";
import type { RunStatus } from "@/api/types.ts";
import { Badge } from "@/components/ui/badge.tsx";

const STATUS_STYLES: Record<RunStatus, { label: string; badge: string; dot: string }> = {
    PENDING: { label: "Pending", badge: "bg-muted text-muted-foreground", dot: "bg-muted-foreground" },
    RUNNING: { label: "Running", badge: "bg-blue-50 text-blue-700", dot: "bg-blue-600 animate-pulse" },
    COMPLETED: { label: "Completed", badge: "bg-green-50 text-green-700", dot: "bg-green-600" },
    FAILED: { label: "Failed", badge: "bg-red-50 text-red-700", dot: "bg-red-600" },
    CANCELLED: { label: "Cancelled", badge: "bg-amber-50 text-amber-800", dot: "bg-amber-500" },
};

export default function StatusBadge({ status }: { status: RunStatus }) {
    const style = STATUS_STYLES[status];

    return (
        <Badge className={style.badge}>
            <span aria-hidden className={cn("size-1.5 rounded-full", style.dot)} />
            {style.label}
        </Badge>
    );
}
