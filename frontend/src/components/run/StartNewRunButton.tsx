import { useState } from "react";
import StartRunDialog from "@/components/run/StartRunDialog.tsx";
import { Button } from "@/components/ui/button.tsx";
import { useWorkflow } from "@/hooks/useWorkflows.ts";

export default function StartNewRunButton({ workflowId }: { workflowId: string }) {
    const workflow = useWorkflow(workflowId);
    const [starting, setStarting] = useState(false);

    return (
        <>
            <Button onClick={() => setStarting(true)} disabled={!workflow.data}>Start a new run</Button>
            {starting && workflow.data && (
                <StartRunDialog workflow={workflow.data} onClose={() => setStarting(false)} />
            )}
        </>
    );
}
