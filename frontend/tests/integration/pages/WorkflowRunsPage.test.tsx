import { act, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { emptyPage, ok, page, stubFetch, testRun, testStep, testUser, testWorkflow } from "../../support/api.ts";
import { renderApp } from "../../support/render-app.tsx";

describe("WorkflowRunsPage", () => {
    it("lands on the new run's page, and the run shows in the history without a manual refresh", async () => {
        let runs: ReturnType<typeof testRun>[] = [];
        stubFetch({
            "POST auth/refresh-token": () => ok({ accessToken: "token-1" }),
            "GET auth/me": () => ok(testUser),
            "GET workflows/workflow-1": () => ok(testWorkflow(1)),
            "GET workflows/workflow-1/executions": () => ok(runs.length > 0 ? page(runs, 0, runs.length) : emptyPage),
            "GET workflows/workflow-1/all-steps": () => ok([testStep("NOTIFY")]),
            "POST workflows/workflow-1/executions": () => {
                runs = [testRun("run-1")];
                return ok(runs[0], 201);
            },
        });
        const router = renderApp("/workflows/workflow-1/runs");
        const user = userEvent.setup();

        await screen.findByText("No runs yet");
        await user.click(screen.getByRole("button", { name: "Run" }));
        const dialog = await screen.findByRole("dialog");
        const start = within(dialog).getByRole("button", { name: "Start run" });
        await waitFor(() => expect(start.hasAttribute("disabled")).toBe(false));
        await user.click(start);

        await waitFor(() => expect(router.state.location.pathname).toBe("/runs/run-1"));

        await act(() => router.navigate(-1));

        const view = await screen.findByRole("link", { name: "View" });
        expect(view.getAttribute("href")).toBe("/runs/run-1");
        expect(screen.queryByText("No runs yet")).toBeNull();
    });
});
