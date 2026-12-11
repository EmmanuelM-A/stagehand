import type { LucideIcon } from "lucide-react";
import type { ReactNode } from "react";

interface EmptyStateProps {
    icon: LucideIcon;
    message: string;
    action?: ReactNode;
}

export default function EmptyState({ icon: Icon, message, action }: EmptyStateProps) {
    return (
        <div className="flex flex-col items-center gap-3 rounded-lg border border-dashed px-4 py-12 text-center">
            <Icon aria-hidden className="size-8 text-muted-foreground" />
            <p className="text-sm text-muted-foreground">{message}</p>
            {action}
        </div>
    );
}
