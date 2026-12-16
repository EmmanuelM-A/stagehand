import { screen, waitFor, within } from "@testing-library/react";
import userEvent, { type UserEvent } from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import type { CreateWorkflow, ReplaceWorkflowSteps, UpdateWorkflow } from "@/api/types.ts";
import { emptyPage, fail, ok, page, stubFetch, testRun, testUser, testWorkflow } from "../../support/api.ts";
import { renderApp } from "../../support/render-app.tsx";

const loggedIn = {
    "POST auth/refresh-token": () => ok({ accessToken: "token-1" }),
    "GET auth/me": () => ok(testUser),
};

function stubCreate() {
    const bodies: CreateWorkflow[] = [];
    const fetchMock = stubFetch({
        ...loggedIn,
        "POST workflows": (init) => {
            bodies.push(JSON.parse(init.body as string) as CreateWorkflow);
            return ok(testWorkflow(1), 201);
        },
    });

    return { bodies, fetchMock };
}

async function addStep(user: UserEvent, label: string) {
    await user.click(screen.getByRole("button", { name: "Add step" }));
    await user.click(await screen.findByRole("menuitem", { name: label }));

    return screen.findByRole("dialog");
}

async function addOperation(user: UserEvent, dialog: HTMLElement, label: string) {
    await user.click(within(dialog).getByRole("button", { name: "Add operation" }));
    await user.click(await screen.findByRole("menuitem", { name: label }));
}

async function finish(user: UserEvent, dialog: HTMLElement, button: "Done" | "Cancel" = "Done") {
    await user.click(within(dialog).getByRole("button", { name: button }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
}

async function save(user: UserEvent, name: string) {
    await user.type(screen.getByLabelText("Name"), name);
    await user.click(screen.getByRole("button", { name: "Save workflow" }));
}

function savedConfigs(body: CreateWorkflow) {
    return body.steps.map(step => ({ stepType: step.stepType, config: JSON.parse(step.config as unknown as string) }));
}

describe("WorkflowBuilderPage", () => {
    it("saves all four step types with each config as a JSON string", async () => {
        const { bodies } = stubCreate();
        const router = renderApp("/workflows/new");
        const user = userEvent.setup();
        await screen.findByLabelText("Name");

        let dialog = await addStep(user, "Validate CSV");
        await user.type(within(dialog).getByLabelText("Required columns"), "date, amount{Enter}");
        await user.type(within(dialog).getByLabelText("Max rows (optional)"), "100");
        await finish(user, dialog);

        dialog = await addStep(user, "Transform");
        await addOperation(user, dialog, "Trim");
        await addOperation(user, dialog, "Rename column");
        await user.type(within(dialog).getByLabelText("From"), "amt");
        await user.type(within(dialog).getByLabelText("To"), "amount");
        await finish(user, dialog);

        dialog = await addStep(user, "Build report");
        await user.type(within(dialog).getByLabelText("Group by (optional)"), "category");
        await user.type(within(dialog).getByLabelText("Sum columns"), "amount{Enter}");
        await finish(user, dialog);

        dialog = await addStep(user, "Send email");
        await user.type(within(dialog).getByLabelText("Message (optional)"), "Import finished");
        await finish(user, dialog);

        await save(user, "Monthly import");

        await waitFor(() => expect(router.state.location.pathname).toBe("/workflows/workflow-1"));
        expect(bodies).toHaveLength(1);
        expect(bodies[0].name).toBe("Monthly import");
        expect(bodies[0].steps.every(step => typeof step.config === "string")).toBe(true);
        expect(savedConfigs(bodies[0])).toEqual([
            { stepType: "VALIDATE", config: { requiredColumns: ["date", "amount"], maxRows: 100 } },
            {
                stepType: "TRANSFORM",
                config: { operations: [{ op: "trim" }, { op: "renameColumn", from: "amt", to: "amount" }] },
            },
            { stepType: "GENERATE_REPORT", config: { groupBy: "category", sumColumns: ["amount"] } },
            { stepType: "NOTIFY", config: { message: "Import finished" } },
        ]);
    });

    it("saves the steps in the order they were moved to", async () => {
        const { bodies } = stubCreate();
        renderApp("/workflows/new");
        const user = userEvent.setup();
        await screen.findByLabelText("Name");

        await finish(user, await addStep(user, "Validate CSV"));
        await finish(user, await addStep(user, "Build report"));
        await finish(user, await addStep(user, "Send email"));

        await user.click(screen.getByRole("button", { name: "Move step 3 up" }));
        await user.click(screen.getByRole("button", { name: "Move step 1 down" }));
        await save(user, "Reordered");

        await waitFor(() => expect(bodies).toHaveLength(1));
        expect(bodies[0].steps.map(step => step.stepType)).toEqual(["NOTIFY", "VALIDATE", "GENERATE_REPORT"]);
    });

    it("leaves the step unchanged when the editor is cancelled", async () => {
        const { bodies } = stubCreate();
        renderApp("/workflows/new");
        const user = userEvent.setup();
        await screen.findByLabelText("Name");

        let dialog = await addStep(user, "Validate CSV");
        await user.type(within(dialog).getByLabelText("Required columns"), "date{Enter}");
        await finish(user, dialog);

        await user.click(screen.getByRole("button", { name: /Validate CSV/ }));
        dialog = await screen.findByRole("dialog");
        await user.click(within(dialog).getByRole("button", { name: "Remove date" }));
        await user.type(within(dialog).getByLabelText("Max rows (optional)"), "5");
        await finish(user, dialog, "Cancel");

        await save(user, "Cancelled edit");

        await waitFor(() => expect(bodies).toHaveLength(1));
        expect(savedConfigs(bodies[0])).toEqual([{ stepType: "VALIDATE", config: { requiredColumns: ["date"] } }]);
    });

    it("blocks saving on a form error and shows it next to the field", async () => {
        const { bodies } = stubCreate();
        renderApp("/workflows/new");
        const user = userEvent.setup();
        await screen.findByLabelText("Name");

        await finish(user, await addStep(user, "Send email"));

        const dialog = await addStep(user, "Transform");
        await addOperation(user, dialog, "Rename column");
        await user.type(within(dialog).getByLabelText("To"), "amount");
        await user.click(within(dialog).getByRole("button", { name: "Done" }));

        const from = within(dialog).getByLabelText("From");
        expect(from.getAttribute("aria-invalid")).toBe("true");
        expect(document.getElementById(from.getAttribute("aria-describedby")!)).toBeTruthy();
        expect(screen.getByRole("dialog")).toBe(dialog);
        expect(bodies).toHaveLength(0);

        await finish(user, dialog, "Cancel");
        await save(user, "Without the invalid step");

        await waitFor(() => expect(bodies).toHaveLength(1));
        expect(bodies[0].steps.map(step => step.stepType)).toEqual(["NOTIFY"]);
    });

    it("shows the new workflow in the list without a manual refresh", async () => {
        let workflows: ReturnType<typeof testWorkflow>[] = [];
        stubFetch({
            ...loggedIn,
            "GET workflows": () => ok(workflows.length > 0 ? page(workflows, 0, workflows.length) : emptyPage),
            "POST workflows": () => {
                workflows = [testWorkflow(1)];
                return ok(workflows[0], 201);
            },
        });
        const router = renderApp("/workflows");
        const user = userEvent.setup();

        await screen.findByText("No workflows yet");
        await user.click(screen.getByRole("link", { name: "New workflow" }));

        await finish(user, await addStep(user, "Send email"));
        await save(user, "Workflow 1");
        await waitFor(() => expect(router.state.location.pathname).toBe("/workflows/workflow-1"));

        await user.click(screen.getByRole("link", { name: "Workflows" }));

        expect(await screen.findByRole("cell", { name: "Workflow 1" })).toBeTruthy();
    });
});

const savedWorkflow = { ...testWorkflow(1), name: "Monthly import", version: 3 };

const savedSteps = [
    { id: "step-0", stepOrder: 0, stepType: "VALIDATE", config: JSON.stringify({ requiredColumns: ["date"] }) },
    { id: "step-1", stepOrder: 1, stepType: "NOTIFY", config: JSON.stringify({ message: "Done" }) },
];

type StepsBody = Omit<ReplaceWorkflowSteps, "steps"> & { steps: { id?: string; stepType: string; config: string }[] };

function stubEdit(overrides: Parameters<typeof stubFetch>[0] = {}) {
    const patches: UpdateWorkflow[] = [];
    const puts: StepsBody[] = [];
    const fetchMock = stubFetch({
        ...loggedIn,
        "GET workflows": () => ok(page([savedWorkflow], 0, 1)),
        "GET workflows/workflow-1": () => ok(savedWorkflow),
        "GET workflows/workflow-1/all-steps": () => ok(savedSteps),
        "PATCH workflows/workflow-1": (init) => {
            const body = JSON.parse(init.body as string) as UpdateWorkflow;
            patches.push(body);
            return ok({ ...savedWorkflow, name: body.newName, version: body.version + 1 });
        },
        "PUT workflows/workflow-1/steps": (init) => {
            const body = JSON.parse(init.body as string) as StepsBody;
            puts.push(body);
            return ok(body.steps.map((step, i) => ({ ...step, id: step.id ?? `new-${i}`, stepOrder: i })));
        },
        ...overrides,
    });

    return { patches, puts, fetchMock };
}

async function openEditor() {
    renderApp("/workflows/workflow-1");
    const name = await screen.findByLabelText("Name");
    await waitFor(() => expect((name as HTMLInputElement).value).toBe("Monthly import"));

    return userEvent.setup();
}

async function rename(user: UserEvent, name: string) {
    await user.clear(screen.getByLabelText("Name"));
    await user.type(screen.getByLabelText("Name"), name);
}

async function editNotifyMessage(user: UserEvent, message: string) {
    await user.click(screen.getByRole("button", { name: /Send email/ }));
    const dialog = await screen.findByRole("dialog");
    await user.clear(within(dialog).getByLabelText("Message (optional)"));
    await user.type(within(dialog).getByLabelText("Message (optional)"), message);
    await finish(user, dialog);
}

describe("WorkflowBuilderPage in edit mode", () => {
    it("loads the workflow's name and steps", async () => {
        stubEdit();
        await openEditor();

        expect(screen.getByRole("heading", { name: "Edit workflow" })).toBeTruthy();
        expect(screen.getByRole("button", { name: /Validate CSV/ })).toBeTruthy();
        expect(screen.getByRole("button", { name: /Send email/ })).toBeTruthy();
    });

    it("sends only the PATCH when only the name changed", async () => {
        const { patches, fetchMock } = stubEdit();
        const user = await openEditor();

        await rename(user, "Quarterly import");
        await user.click(screen.getByRole("button", { name: "Save workflow" }));

        await waitFor(() => expect(patches).toEqual([{ newName: "Quarterly import", version: 3 }]));
        expect(fetchMock.requests()).not.toContain("PUT workflows/workflow-1/steps");
    });

    it("sends only the PUT when only the steps changed, keeping existing step ids", async () => {
        const { puts, fetchMock } = stubEdit();
        const user = await openEditor();

        await editNotifyMessage(user, "All done");
        await user.click(screen.getByRole("button", { name: "Remove step 1" }));
        await finish(user, await addStep(user, "Build report"));
        await user.click(screen.getByRole("button", { name: "Save workflow" }));

        await waitFor(() => expect(puts).toHaveLength(1));
        expect(fetchMock.requests()).not.toContain("PATCH workflows/workflow-1");
        expect(puts[0].version).toBe(3);
        expect(puts[0].steps.map(({ id, stepType, config }) => ({ id, stepType, config: JSON.parse(config) })))
            .toEqual([
                { id: "step-1", stepType: "NOTIFY", config: { message: "All done" } },
                { id: undefined, stepType: "GENERATE_REPORT", config: {} },
            ]);
    });

    it("renames and edits steps in one save, using the version from the rename for the steps", async () => {
        const { patches, puts } = stubEdit();
        const user = await openEditor();

        await rename(user, "Quarterly import");
        await editNotifyMessage(user, "All done");
        await user.click(screen.getByRole("button", { name: "Save workflow" }));

        await waitFor(() => expect(puts).toHaveLength(1));
        expect(patches).toEqual([{ newName: "Quarterly import", version: 3 }]);
        expect(puts[0].version).toBe(4);
    });

    it("offers a reload on a version conflict, and Reload shows the latest version", async () => {
        let latest = savedWorkflow;
        const { puts } = stubEdit({
            "GET workflows/workflow-1": () => ok(latest),
            "PUT workflows/workflow-1/steps": () => {
                latest = { ...savedWorkflow, name: "Changed elsewhere", version: 4 };
                return fail(409, "WORKFLOW_UPDATE_CONFLICT");
            },
        });
        const user = await openEditor();

        await editNotifyMessage(user, "All done");
        await user.click(screen.getByRole("button", { name: "Save workflow" }));
        await user.click(await screen.findByRole("button", { name: "Reload" }));

        await waitFor(() => expect((screen.getByLabelText("Name") as HTMLInputElement).value)
            .toBe("Changed elsewhere"));
        expect(screen.queryByRole("button", { name: "Reload" })).toBeNull();
        expect(screen.queryByRole("alert")).toBeNull();
        expect(puts).toHaveLength(0);
    });

    it("links to the active run when the steps can't change while a run is in progress", async () => {
        stubEdit({
            "PUT workflows/workflow-1/steps": () => fail(409, "WORKFLOW_HAS_ACTIVE_EXECUTION"),
            "GET workflows/workflow-1/executions": () => ok(page(
                [{ ...testRun("run-2"), status: "RUNNING" }, { ...testRun("run-1"), status: "COMPLETED" }],
                0,
                2,
            )),
        });
        const user = await openEditor();

        await editNotifyMessage(user, "All done");
        await user.click(screen.getByRole("button", { name: "Save workflow" }));

        const link = await screen.findByRole("link", { name: "View the run" });
        expect(link.getAttribute("href")).toBe("/runs/run-2");
        expect(screen.queryByRole("button", { name: "Reload" })).toBeNull();
    });

    it("asks before leaving with unsaved changes", async () => {
        stubEdit();
        const user = await openEditor();

        await rename(user, "Unsaved name");
        await user.click(screen.getByRole("link", { name: "Workflows" }));

        const dialog = await screen.findByRole("alertdialog");
        await user.click(within(dialog).getByRole("button", { name: "Cancel" }));
        await waitFor(() => expect(screen.queryByRole("alertdialog")).toBeNull());
        expect((screen.getByLabelText("Name") as HTMLInputElement).value).toBe("Unsaved name");

        await user.click(screen.getByRole("link", { name: "Workflows" }));
        await user.click(within(await screen.findByRole("alertdialog")).getByRole("button", { name: "Leave" }));

        expect(await screen.findByRole("cell", { name: "Monthly import" })).toBeTruthy();
    });

    it("leaves without asking after saving", async () => {
        const { patches } = stubEdit();
        const user = await openEditor();

        await rename(user, "Quarterly import");
        await user.click(screen.getByRole("button", { name: "Save workflow" }));
        await waitFor(() => expect(patches).toHaveLength(1));
        await waitFor(() => expect(screen.getByRole("button", { name: "Save workflow" }).hasAttribute("disabled"))
            .toBe(false));

        await user.click(screen.getByRole("link", { name: "Workflows" }));

        expect(await screen.findByRole("cell", { name: "Monthly import" })).toBeTruthy();
        expect(screen.queryByRole("alertdialog")).toBeNull();
    });

    it("shows not found for a malformed workflow id", async () => {
        stubFetch({
            ...loggedIn,
            "GET workflows/not-a-uuid": () => fail(400),
            "GET workflows/not-a-uuid/all-steps": () => fail(400),
        });
        renderApp("/workflows/not-a-uuid");

        const back = await screen.findByRole("link", { name: "Back to workflows" });
        expect(back.getAttribute("href")).toBe("/workflows");
        expect(screen.queryByLabelText("Name")).toBeNull();
    });

    it("disables Save while saving", async () => {
        let respond!: () => void;
        stubEdit({
            "PATCH workflows/workflow-1": () => new Promise((resolve) => {
                respond = () => resolve(ok({ ...savedWorkflow, name: "Quarterly import", version: 4 }));
            }),
        });
        const user = await openEditor();

        await rename(user, "Quarterly import");
        await user.click(screen.getByRole("button", { name: "Save workflow" }));

        const saving = await screen.findByRole("button", { name: "Saving…" });
        expect(saving.hasAttribute("disabled")).toBe(true);

        respond();

        await waitFor(() => expect(screen.getByRole("button", { name: "Save workflow" }).hasAttribute("disabled"))
            .toBe(false));
    });
});
