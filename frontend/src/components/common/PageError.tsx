import { Link } from "react-router";
import { SearchXIcon } from "lucide-react";
import { ApiError } from "@/api/client.ts";
import EmptyState from "@/components/common/EmptyState.tsx";
import ErrorAlert from "@/components/common/ErrorAlert.tsx";
import { buttonVariants } from "@/components/ui/button.tsx";

const NOT_FOUND_STATUSES = [400, 403, 404];

interface PageErrorProps {
    error: unknown;
    backTo: string;
    backLabel: string;
    onRetry: () => void;
}

/**
 * For a page's main query: a missing, malformed or someone else's id shows as not found,
 * any other failure as an `ErrorAlert` with Retry.
 */
export default function PageError({ error, backTo, backLabel, onRetry }: PageErrorProps) {
    if (error instanceof ApiError && NOT_FOUND_STATUSES.includes(error.status)) {
        return (
            <EmptyState
                icon={SearchXIcon}
                message="Not found or you don't have access"
                action={<Link to={backTo} className={buttonVariants({ variant: "outline" })}>{backLabel}</Link>}
            />
        );
    }

    return <ErrorAlert error={error} onRetry={onRetry} />;
}
