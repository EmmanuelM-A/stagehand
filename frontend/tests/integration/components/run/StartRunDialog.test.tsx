import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { ok, page, stubFetch, testFile, testRun, testStep, testUser, testWorkflow } from "../../../support/api.ts";
import { renderApp } from "../../../support/render-app.tsx";

const loggedIn = {
    "POST auth/refresh-token": () => ok({ accessToken: "token-1" }),
    "GET auth/me": () => ok(testUser),
    "GET workflows": () => ok(page([testWorkflow(1)], 0, 1)),
};

async function openDialog() {
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Run now" }));

    return { user, dialog: await screen.findByRole("dialog") };
}

describe("StartRunDialog", () => {
    it("starts a workflow with only a NOTIFY step from a confirm, without a file", async () => {
        const bodies: (BodyInit | null | undefined)[] = [];
        stubFetch({
            ...loggedIn,
            "GET workflows/workflow-1/all-steps": () => ok([testStep("NOTIFY")]),
            "POST workflows/workflow-1/executions": (init) => {
                bodies.push(init.body);
                return ok(testRun("run-1"), 201);
            },
        });
        const router = renderApp("/workflows");
        const { user, dialog } = await openDialog();

        const start = await within(dialog).findByRole("button", { name: "Start run" });
        await waitFor(() => expect(start.hasAttribute("disabled")).toBe(false));
        expect(within(dialog).queryByRole("radiogroup")).toBeNull();
        expect(within(dialog).queryByLabelText("CSV file")).toBeNull();

        await user.click(start);

        await waitFor(() => expect(router.state.location.pathname).toBe("/runs/run-1"));
        expect(bodies).toEqual([undefined]);
    });

    it("can't start a workflow with a data step until a file is picked", async () => {
        const bodies: string[] = [];
        const fetchMock = stubFetch({
            ...loggedIn,
            "GET workflows/workflow-1/all-steps": () => ok([testStep("VALIDATE"), testStep("NOTIFY", 1)]),
            "GET files": () => ok(page([testFile(1), testFile(2)], 0, 2)),
            "POST workflows/workflow-1/executions": (init) => {
                bodies.push(init.body as string);
                return ok(testRun("run-1"), 201);
            },
        });
        const router = renderApp("/workflows");
        const { user, dialog } = await openDialog();

        await within(dialog).findByRole("radio", { name: /file-2\.csv/ });
        const start = within(dialog).getByRole("button", { name: "Start run" });
        expect(start.hasAttribute("disabled")).toBe(true);

        await user.click(start);
        expect(fetchMock.requests()).not.toContain("POST workflows/workflow-1/executions");

        await user.click(within(dialog).getByRole("radio", { name: /file-2\.csv/ }));
        await user.click(start);

        await waitFor(() => expect(router.state.location.pathname).toBe("/runs/run-1"));
        expect(bodies.map(body => JSON.parse(body) as unknown)).toEqual([{ fileId: "file-2" }]);
    });

    it("selects a file uploaded inside the dialog and starts the run with it", async () => {
        const bodies: string[] = [];
        let files = [testFile(1)];
        stubFetch({
            ...loggedIn,
            "GET workflows/workflow-1/all-steps": () => ok([testStep("TRANSFORM")]),
            "GET files": () => ok(page(files, 0, files.length)),
            "POST files": () => {
                files = [testFile(2), ...files];
                return ok(testFile(2), 201);
            },
            "POST workflows/workflow-1/executions": (init) => {
                bodies.push(init.body as string);
                return ok(testRun("run-1"), 201);
            },
        });
        const router = renderApp("/workflows");
        const { user, dialog } = await openDialog();

        await within(dialog).findByRole("radio", { name: /file-1\.csv/ });
        await user.upload(within(dialog).getByLabelText("CSV file"), new File(["a,b\n"], "file-2.csv"));

        const uploaded = await within(dialog).findByRole<HTMLInputElement>("radio", { name: /file-2\.csv/ });
        await waitFor(() => expect(uploaded.checked).toBe(true));

        await user.click(within(dialog).getByRole("button", { name: "Start run" }));

        await waitFor(() => expect(router.state.location.pathname).toBe("/runs/run-1"));
        expect(bodies.map(body => JSON.parse(body) as unknown)).toEqual([{ fileId: "file-2" }]);
    });
});
