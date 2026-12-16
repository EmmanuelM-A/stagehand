import { useState } from "react";
import { useNavigate, useParams } from "react-router";
import { toast } from "sonner";
import { ApiError } from "@/api/client.ts";
import type { ViewableWorkflow, ViewableWorkflowStep } from "@/api/types.ts";
import ErrorAlert from "@/components/common/ErrorAlert.tsx";
import ActiveRunAlert from "@/components/workflow/ActiveRunAlert.tsx";
import { draftStepFrom, sameSteps } from "@/components/workflow/draft-step.ts";
import VersionConflictAlert from "@/components/workflow/VersionConflictAlert.tsx";
import WorkflowEditor, { type WorkflowDraft } from "@/components/workflow/WorkflowEditor.tsx";
import {
    useAllWorkflowSteps,
    useCreateWorkflow,
    useReplaceWorkflowSteps,
    useUpdateWorkflow,
    useWorkflow,
} from "@/hooks/useWorkflows.ts";
import PageError from "@/components/common/PageError.tsx";

const EMPTY_DRAFT: WorkflowDraft = { name: "", steps: [] };

function CreateWorkflow() {
    const createWorkflow = useCreateWorkflow();
    const navigate = useNavigate();

    async function handleSave({ name, steps }: WorkflowDraft) {
        const workflow = await createWorkflow.mutateAsync({
            name,
            steps: steps.map(({ stepType, config }) => ({ stepType, config })),
        });

        toast.success("Workflow saved");
        void navigate(`/workflows/${workflow.id}`);
    }

    return (
        <WorkflowEditor title="New workflow" initial={EMPTY_DRAFT} pending={createWorkflow.isPending} onSave={handleSave}>
            {createWorkflow.error && <ErrorAlert error={createWorkflow.error} />}
        </WorkflowEditor>
    );
}

function toDraft(workflow: ViewableWorkflow, steps: ViewableWorkflowStep[]): WorkflowDraft {
    return { name: workflow.name, steps: steps.map(draftStepFrom) };
}

function EditWorkflow({ workflowId }: { workflowId: string }) {
    const workflow = useWorkflow(workflowId);
    const steps = useAllWorkflowSteps(workflowId);
    const updateWorkflow = useUpdateWorkflow();
    const replaceSteps = useReplaceWorkflowSteps();
    const [editorKey, setEditorKey] = useState(0);
    const [reloading, setReloading] = useState(false);

    const saveError = replaceSteps.error ?? updateWorkflow.error;
    const conflictCode = saveError instanceof ApiError && saveError.status === 409 ? saveError.code : null;
    const versionConflict = conflictCode === "WORKFLOW_UPDATE_CONFLICT";
    const activeRunConflict = conflictCode === "WORKFLOW_HAS_ACTIVE_EXECUTION";

    async function handleSave(draft: WorkflowDraft) {
        if (!workflow.data || !steps.data) return;

        updateWorkflow.reset();
        replaceSteps.reset();

        const saved = toDraft(workflow.data, steps.data);
        let version = workflow.data.version;

        if (draft.name !== saved.name) {
            const renamed = await updateWorkflow.mutateAsync({ workflowId, body: { newName: draft.name, version } });
            version = renamed.version;
        }

        if (!sameSteps(draft.steps, saved.steps)) {
            await replaceSteps.mutateAsync({
                workflowId,
                body: { version, steps: draft.steps.map(({ id, stepType, config }) => ({ id, stepType, config })) },
            });
        }

        toast.success("Workflow saved");
    }

    async function handleReload() {
        setReloading(true);
        await Promise.all([workflow.refetch(), steps.refetch()]);
        updateWorkflow.reset();
        replaceSteps.reset();
        setEditorKey(current => current + 1);
        setReloading(false);
    }

    const loadError = workflow.error ?? steps.error;
    if (loadError) {
        return (
            <PageError
                error={loadError}
                backTo="/workflows"
                backLabel="Back to workflows"
                onRetry={() => void Promise.all([workflow.refetch(), steps.refetch()])}
            />
        );
    }
    if (!workflow.data || !steps.data) return <p className="text-sm text-muted-foreground">Loading workflow…</p>;

    return (
        <WorkflowEditor
            key={editorKey}
            title="Edit workflow"
            initial={toDraft(workflow.data, steps.data)}
            pending={updateWorkflow.isPending || replaceSteps.isPending}
            onSave={handleSave}
        >
            {versionConflict && <VersionConflictAlert onReload={() => void handleReload()} reloading={reloading} />}
            {activeRunConflict && <ActiveRunAlert workflowId={workflowId} />}
            {saveError && !versionConflict && !activeRunConflict && <ErrorAlert error={saveError} />}
        </WorkflowEditor>
    );
}

export default function WorkflowBuilderPage() {
    const { id } = useParams();

    return id ? <EditWorkflow key={id} workflowId={id} /> : <CreateWorkflow />;
}
