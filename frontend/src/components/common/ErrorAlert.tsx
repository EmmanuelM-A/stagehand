import { CircleAlertIcon } from "lucide-react";
import { ApiError } from "@/api/client.ts";
import { Alert, AlertAction, AlertDescription } from "@/components/ui/alert.tsx";
import { Button } from "@/components/ui/button.tsx";

interface ErrorAlertProps {
    error: unknown;
    onRetry?: () => void;
}

export default function ErrorAlert({ error, onRetry }: ErrorAlertProps) {
    const message = error instanceof ApiError ? error.message : "Something went wrong. Please try again.";

    return (
        <Alert variant="destructive">
            <CircleAlertIcon />
            <AlertDescription>{message}</AlertDescription>
            {onRetry && (
                <AlertAction>
                    <Button variant="outline" size="sm" onClick={onRetry}>Retry</Button>
                </AlertAction>
            )}
        </Alert>
    );
}
