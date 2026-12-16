import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { emptyPage, noContent, ok, page, stubFetch, testUser, testWorkflow } from "../../support/api.ts";
import { renderApp } from "../../support/render-app.tsx";

const loggedIn = {
    "POST auth/refresh-token": () => ok({ accessToken: "token-1" }),
    "GET auth/me": () => ok(testUser),
};

describe("WorkflowsPage", () => {
    it("shows the empty state to a new account", async () => {
        stubFetch({ ...loggedIn, "GET workflows": () => ok(emptyPage) });
        renderApp("/workflows");

        expect(await screen.findByText("No workflows yet")).toBeTruthy();
        expect(screen.getByRole("link", { name: "Create your first workflow" }).getAttribute("href"))
            .toBe("/workflows/new");
        expect(screen.queryByRole("table")).toBeNull();
    });

    it("moves through the pages with Next and Previous", async () => {
        const workflows = Array.from({ length: 12 }, (_, i) => testWorkflow(i + 1));
        stubFetch({
            ...loggedIn,
            "GET workflows": (_, url) => {
                const number = Number(url.searchParams.get("page"));
                return ok(page(workflows.slice(number * 10, number * 10 + 10), number, workflows.length));
            },
        });
        const router = renderApp("/workflows");
        const user = userEvent.setup();

        expect(await screen.findByText("Workflow 1")).toBeTruthy();
        expect(screen.getByText("Page 1 of 2")).toBeTruthy();

        await user.click(screen.getByRole("button", { name: "Next" }));

        expect(await screen.findByText("Workflow 11")).toBeTruthy();
        expect(screen.queryByText("Workflow 1")).toBeNull();
        expect(screen.getByText("Page 2 of 2")).toBeTruthy();
        expect(router.state.location.search).toBe("?page=2");

        await user.click(screen.getByRole("button", { name: "Previous" }));

        expect(await screen.findByText("Workflow 1")).toBeTruthy();
        expect(screen.queryByText("Workflow 11")).toBeNull();
        expect(router.state.location.search).toBe("");
    });

    it("deletes nothing when the confirmation is cancelled", async () => {
        const fetchMock = stubFetch({ ...loggedIn, "GET workflows": () => ok(page([testWorkflow(1)], 0, 1)) });
        renderApp("/workflows");
        const user = userEvent.setup();

        await user.click(await screen.findByRole("button", { name: "Delete" }));
        await user.click(within(await screen.findByRole("alertdialog")).getByRole("button", { name: "Cancel" }));

        await waitFor(() => expect(screen.queryByRole("alertdialog")).toBeNull());
        expect(screen.getByText("Workflow 1")).toBeTruthy();
        expect(fetchMock.requests()).not.toContain("DELETE workflows/workflow-1");
    });

    it("removes a deleted workflow from the list without a manual refresh", async () => {
        let workflows = [testWorkflow(1), testWorkflow(2)];
        stubFetch({
            ...loggedIn,
            "GET workflows": () => ok(page(workflows, 0, workflows.length)),
            "DELETE workflows/workflow-1": () => {
                workflows = workflows.filter(workflow => workflow.id !== "workflow-1");
                return noContent();
            },
        });
        renderApp("/workflows");
        const user = userEvent.setup();

        const row = (await screen.findByText("Workflow 1")).closest("tr")!;
        await user.click(within(row).getByRole("button", { name: "Delete" }));
        await user.click(within(await screen.findByRole("alertdialog")).getByRole("button", { name: "Delete" }));

        await waitFor(() => expect(screen.queryByText("Workflow 1")).toBeNull());
        expect(screen.getByText("Workflow 2")).toBeTruthy();
    });

    it("shows skeleton rows while the list loads", async () => {
        let respond!: () => void;
        stubFetch({
            ...loggedIn,
            "GET workflows": () => new Promise((resolve) => {
                respond = () => resolve(ok(page([testWorkflow(1)], 0, 1)));
            }),
        });
        renderApp("/workflows");

        expect((await screen.findByText("Loading workflows…")).closest("[role=status]")).toBeTruthy();
        expect(screen.queryByRole("table")).toBeNull();

        respond();

        expect(await screen.findByRole("cell", { name: "Workflow 1" })).toBeTruthy();
        expect(screen.queryByText("Loading workflows…")).toBeNull();
    });

    it("shows the error with Retry while the gateway is down, and Retry works once it's back", async () => {
        let up = false;
        stubFetch({
            ...loggedIn,
            "GET workflows": () => {
                if (!up) throw new TypeError("Failed to fetch");
                return ok(page([testWorkflow(1)], 0, 1));
            },
        });
        renderApp("/workflows");
        const user = userEvent.setup();

        const retry = await screen.findByRole("button", { name: "Retry" }, { timeout: 5000 });
        expect(screen.getByRole("alert")).toBeTruthy();

        up = true;
        await user.click(retry);

        expect(await screen.findByRole("cell", { name: "Workflow 1" })).toBeTruthy();
        expect(screen.queryByRole("alert")).toBeNull();
    }, 10_000);
});
