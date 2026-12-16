import { Link } from "react-router";
import { useWorkflow } from "@/hooks/useWorkflows.ts";

export default function RunWorkflowName({ workflowId }: { workflowId: string }) {
    const workflow = useWorkflow(workflowId);

    if (workflow.error) return <>Unknown workflow</>;
    if (!workflow.data) return <>Loading…</>;

    return <Link to={`/workflows/${workflowId}/runs`} className="hover:underline">{workflow.data.name}</Link>;
}
