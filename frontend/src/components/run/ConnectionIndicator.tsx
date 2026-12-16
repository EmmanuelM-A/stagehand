import { cn } from "cn";
import type { ExecutionStreamStatus } from "@/hooks/useExecutions.ts";

const INDICATORS: Record<Exclude<ExecutionStreamStatus, "closed">, { label: string; dot: string }> = {
    connecting: { label: "Connecting…", dot: "bg-muted-foreground" },
    open: { label: "Live", dot: "bg-green-600 animate-pulse" },
    reconnecting: { label: "Reconnecting…", dot: "bg-amber-500 animate-pulse" },
    error: { label: "Disconnected", dot: "bg-red-600" },
};

export default function ConnectionIndicator({ status }: { status: ExecutionStreamStatus }) {
    if (status === "closed") return null;

    const indicator = INDICATORS[status];

    return (
        <span role="status" className="flex items-center gap-1.5 text-sm text-muted-foreground">
            <span aria-hidden className={cn("size-2 rounded-full", indicator.dot)} />
            {indicator.label}
        </span>
    );
}
