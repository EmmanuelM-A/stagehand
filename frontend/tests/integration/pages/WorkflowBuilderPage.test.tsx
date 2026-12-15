import { screen, waitFor, within } from "@testing-library/react";
import userEvent, { type UserEvent } from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import type { CreateWorkflow } from "@/api/types.ts";
import { emptyPage, ok, page, stubFetch, testUser, testWorkflow } from "../../support/api.ts";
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
