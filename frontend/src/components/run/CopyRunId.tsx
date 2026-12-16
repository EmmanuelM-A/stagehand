import { CopyIcon } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button.tsx";

export default function CopyRunId({ runId }: { runId: string }) {
    function handleCopy() {
        navigator.clipboard.writeText(runId).then(
            () => toast.success("Run ID copied"),
            () => toast.error("Couldn't copy the run ID"),
        );
    }

    return (
        <div className="flex items-center gap-2 text-xs text-muted-foreground">
            <span>Run ID</span>
            <code className="rounded bg-muted px-1.5 py-0.5">{runId}</code>
            <Button variant="ghost" size="icon-xs" aria-label="Copy run ID" onClick={handleCopy}>
                <CopyIcon />
            </Button>
        </div>
    );
}
