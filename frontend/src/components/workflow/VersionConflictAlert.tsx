import { CircleAlertIcon } from "lucide-react";
import { Alert, AlertAction, AlertDescription } from "@/components/ui/alert.tsx";
import { Button } from "@/components/ui/button.tsx";
import { Spinner } from "@/components/ui/spinner.tsx";

interface VersionConflictAlertProps {
    onReload: () => void;
    reloading: boolean;
}

export default function VersionConflictAlert({ onReload, reloading }: VersionConflictAlertProps) {
    return (
        <Alert variant="destructive">
            <CircleAlertIcon />
            <AlertDescription>
                This workflow changed since you opened it. Reload to see the latest version.
            </AlertDescription>
            <AlertAction>
                <Button variant="outline" size="sm" onClick={onReload} disabled={reloading}>
                    {reloading && <Spinner aria-hidden />}
                    {reloading ? "Reloading…" : "Reload"}
                </Button>
            </AlertAction>
        </Alert>
    );
}
