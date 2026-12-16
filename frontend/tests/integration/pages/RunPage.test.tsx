import { act, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import {
    emptyPage,
    eventStream,
    fail,
    ok,
    page,
    stubFetch,
    testFile,
    testJob,
    testRun,
    testStep,
    testUser,
    testWorkflow,
} from "../../support/api.ts";
import { renderApp } from "../../support/render-app.tsx";

const loggedIn = {
    "POST auth/refresh-token": () => ok({ accessToken: "token-1" }),
    "GET auth/me": () => ok(testUser),
    "GET workflows/workflow-1": () => ok(testWorkflow(1)),
};

function run(status: string, overrides: Record<string, unknown> = {}) {
    return { ...testRun("run-1"), status, startedAt: "2026-01-01T00:00:00Z", ...overrides };
}

function streamRequests(requests: string[]) {
    return requests.filter(request => request === "GET executions/run-1/stream");
}

describe("RunPage", () => {
    it("shows the run's workflow, status, input file and steps", async () => {
        const finished = run("COMPLETED", { finishedAt: "2026-01-01T00:01:00Z", inputFileId: "file-1" });
        const jobs = [testJob(0, "VALIDATE", "COMPLETED"), testJob(1, "NOTIFY", "COMPLETED")];
        stubFetch({
            ...loggedIn,
            "GET executions/run-1": () => ok(finished),
            "GET executions/run-1/jobs": () => ok(page(jobs, 0, jobs.length)),
            "GET files/file-1": () => ok(testFile(1)),
            "GET executions/run-1/stream": (init) => {
                const stream = eventStream(init);
                stream.send("snapshot", { execution: finished, jobs });
                stream.close();
                return stream.response;
            },
        });
        renderApp("/runs/run-1");

        expect((await screen.findByRole("link", { name: "Workflow 1" })).getAttribute("href"))
            .toBe("/workflows/workflow-1/runs");
        expect(await screen.findByText("file-1.csv")).toBeTruthy();
        expect(await screen.findByText("Validate CSV")).toBeTruthy();
        expect(screen.getByText("Send email")).toBeTruthy();
        expect(screen.getAllByText("Completed")).toHaveLength(3);
        expect(screen.queryByRole("button", { name: "Cancel run" })).toBeNull();
    });

    it("closes the stream straight after the snapshot of a finished run", async () => {
        const finished = run("COMPLETED");
        const fetchMock = stubFetch({
            ...loggedIn,
            "GET executions/run-1": () => ok(finished),
            "GET executions/run-1/jobs": () => ok(emptyPage),
            "GET executions/run-1/stream": (init) => {
                const stream = eventStream(init);
                stream.send("snapshot", { execution: finished, jobs: [] });
                stream.close();
                return stream.response;
            },
        });
        renderApp("/runs/run-1");

        await waitFor(() => expect(streamRequests(fetchMock.requests())).toHaveLength(1));
        await waitFor(() => expect(screen.queryByText("Connecting…")).toBeNull());
        expect(screen.queryByText("Live")).toBeNull();
        expect(screen.queryByText("Reconnecting…")).toBeNull();
        expect(streamRequests(fetchMock.requests())).toHaveLength(1);
    });

    it("updates job and run statuses live without a reload", async () => {
        let done = false;
        let stream!: ReturnType<typeof eventStream>;
        const current = () => (done ? run("COMPLETED", { reportFileId: "file-9" }) : run("RUNNING"));
        const currentJobs = () => [testJob(0, "GENERATE_REPORT", done ? "COMPLETED" : "RUNNING")];
        stubFetch({
            ...loggedIn,
            "GET executions/run-1": () => ok(current()),
            "GET executions/run-1/jobs": () => ok(page(currentJobs(), 0, 1)),
            "GET executions/run-1/stream": (init) => {
                stream = eventStream(init);
                stream.send("snapshot", { execution: current(), jobs: currentJobs() });
                return stream.response;
            },
        });
        renderApp("/runs/run-1");

        await screen.findByText("Live");
        expect(screen.getAllByText("Running")).toHaveLength(2);

        done = true;
        stream.send("job", {
            executionId: "run-1",
            jobExecutionId: "job-0",
            stepId: "step-0",
            jobStatus: "COMPLETED",
            runStatus: null,
        });
        stream.send("run", {
            executionId: "run-1",
            jobExecutionId: null,
            stepId: null,
            jobStatus: null,
            runStatus: "COMPLETED",
        });
        stream.close();

        await screen.findByRole("button", { name: "Download report" });
        expect(screen.queryByText("Running")).toBeNull();
        expect(screen.getAllByText("Completed")).toHaveLength(2);
        expect(screen.queryByText("Live")).toBeNull();
    });

    it("cancels a running run after a confirm", async () => {
        const fetchMock = stubFetch({
            ...loggedIn,
            "GET executions/run-1": () => ok(run("RUNNING")),
            "GET executions/run-1/jobs": () => ok(page([testJob(0, "NOTIFY")], 0, 1)),
            "GET executions/run-1/stream": (init) => {
                const stream = eventStream(init);
                stream.send("snapshot", { execution: run("RUNNING"), jobs: [] });
                return stream.response;
            },
            "POST executions/run-1/cancel": () => ok(run("CANCELLED")),
        });
        renderApp("/runs/run-1");
        const user = userEvent.setup();

        await user.click(await screen.findByRole("button", { name: "Cancel run" }));
        const dialog = await screen.findByRole("alertdialog");
        expect(fetchMock.requests()).not.toContain("POST executions/run-1/cancel");
        await user.click(within(dialog).getByRole("button", { name: "Cancel run" }));

        expect(await screen.findByText("Cancelled")).toBeTruthy();
        expect(fetchMock.requests()).toContain("POST executions/run-1/cancel");
        expect(screen.queryByRole("button", { name: "Cancel run" })).toBeNull();
    });

    it("shows the conflict and refetches the run when it finished before the cancel", async () => {
        let finished = false;
        const fetchMock = stubFetch({
            ...loggedIn,
            "GET executions/run-1": () => ok(finished ? run("COMPLETED") : run("RUNNING")),
            "GET executions/run-1/jobs": () => ok(emptyPage),
            "GET executions/run-1/stream": (init) => {
                const stream = eventStream(init);
                stream.send("snapshot", { execution: run("RUNNING"), jobs: [] });
                return stream.response;
            },
            "POST executions/run-1/cancel": () => {
                finished = true;
                return fail(409);
            },
        });
        renderApp("/runs/run-1");
        const user = userEvent.setup();

        await screen.findByText("Live");
        await user.click(screen.getByRole("button", { name: "Cancel run" }));
        await user.click(within(await screen.findByRole("alertdialog")).getByRole("button", { name: "Cancel run" }));

        expect(await screen.findByText("Completed")).toBeTruthy();
        expect(screen.getByRole("alert")).toBeTruthy();
        expect(screen.queryByText("Cancelled")).toBeNull();
        expect(fetchMock.requests().filter(request => request === "GET executions/run-1").length)
            .toBeGreaterThan(1);
    });

    it("shows the failed job's error and resumes the run on retry", async () => {
        const failedJob = { ...testJob(0, "VALIDATE", "FAILED"), lastError: "Column price is not numeric" };
        const fetchMock = stubFetch({
            ...loggedIn,
            "GET executions/run-1": () => ok(run("FAILED")),
            "GET executions/run-1/jobs": () => ok(page([failedJob], 0, 1)),
            "GET executions/run-1/stream": (init) => {
                const stream = eventStream(init);
                const execution = streamRequests(fetchMock.requests()).length > 1 ? run("RUNNING") : run("FAILED");
                stream.send("snapshot", { execution, jobs: [] });
                if (execution.status === "FAILED") stream.close();
                return stream.response;
            },
            "POST executions/run-1/retry": () => ok(run("RUNNING")),
        });
        renderApp("/runs/run-1");
        const user = userEvent.setup();

        const lastError = await screen.findByText("Column price is not numeric");
        expect(lastError.closest("details")?.open).toBe(true);

        await waitFor(() => expect(screen.queryByText("Connecting…")).toBeNull());
        await user.click(screen.getByRole("button", { name: "Retry from failed step" }));

        expect(await screen.findByText("Live")).toBeTruthy();
        expect(fetchMock.requests()).toContain("POST executions/run-1/retry");
        expect(streamRequests(fetchMock.requests())).toHaveLength(2);
        expect(screen.queryByRole("button", { name: "Retry from failed step" })).toBeNull();
    });

    it("offers a new run when the retry conflicts", async () => {
        stubFetch({
            ...loggedIn,
            "GET executions/run-1": () => ok(run("FAILED")),
            "GET executions/run-1/jobs": () => ok(emptyPage),
            "GET workflows/workflow-1/all-steps": () => ok([testStep("NOTIFY")]),
            "GET executions/run-1/stream": (init) => {
                const stream = eventStream(init);
                stream.send("snapshot", { execution: run("FAILED"), jobs: [] });
                stream.close();
                return stream.response;
            },
            "POST executions/run-1/retry": () => fail(409),
        });
        renderApp("/runs/run-1");
        const user = userEvent.setup();

        await user.click(await screen.findByRole("button", { name: "Retry from failed step" }));
        await user.click(await screen.findByRole("button", { name: "Start a new run" }));

        const dialog = await screen.findByRole("dialog");
        expect(within(dialog).getByText("Run Workflow 1")).toBeTruthy();
    });

    it("shows Reconnecting… when the network drops, then resyncs", async () => {
        let attempts = 0;
        stubFetch({
            ...loggedIn,
            "GET executions/run-1": () => ok(run("RUNNING")),
            "GET executions/run-1/jobs": () => ok(emptyPage),
            "GET executions/run-1/stream": (init) => {
                attempts += 1;
                if (attempts === 1) throw new TypeError("Failed to fetch");

                const stream = eventStream(init);
                stream.send("snapshot", { execution: run("RUNNING"), jobs: [] });
                return stream.response;
            },
        });
        renderApp("/runs/run-1");

        expect(await screen.findByText("Reconnecting…")).toBeTruthy();
        expect(await screen.findByText("Live", {}, { timeout: 3000 })).toBeTruthy();
        expect(attempts).toBe(2);
    });

    it("closes the stream when leaving the page", async () => {
        let signal: AbortSignal | null | undefined;
        stubFetch({
            ...loggedIn,
            "GET workflows": () => ok(emptyPage),
            "GET executions/run-1": () => ok(run("RUNNING")),
            "GET executions/run-1/jobs": () => ok(emptyPage),
            "GET executions/run-1/stream": (init) => {
                signal = init.signal;
                const stream = eventStream(init);
                stream.send("snapshot", { execution: run("RUNNING"), jobs: [] });
                return stream.response;
            },
        });
        const router = renderApp("/runs/run-1");

        await screen.findByText("Live");
        expect(signal?.aborted).toBe(false);

        await act(() => router.navigate("/workflows"));

        await waitFor(() => expect(signal?.aborted).toBe(true));
    });

    it("moves through the steps with Next", async () => {
        const jobs = Array.from({ length: 12 }, (_, i) => testJob(i, "NOTIFY", "COMPLETED"));
        stubFetch({
            ...loggedIn,
            "GET executions/run-1": () => ok(run("COMPLETED")),
            "GET executions/run-1/jobs": (_, url) => {
                const number = Number(url.searchParams.get("page"));
                return ok(page(jobs.slice(number * 10, number * 10 + 10), number, jobs.length));
            },
            "GET executions/run-1/stream": (init) => {
                const stream = eventStream(init);
                stream.send("snapshot", { execution: run("COMPLETED"), jobs });
                stream.close();
                return stream.response;
            },
        });
        const router = renderApp("/runs/run-1");
        const user = userEvent.setup();

        await screen.findByText("Step 10");
        expect(screen.queryByText("Step 11")).toBeNull();

        await user.click(screen.getByRole("button", { name: "Next" }));

        expect(await screen.findByText("Step 11")).toBeTruthy();
        expect(router.state.location.search).toBe("?page=2");
    });

    it("asks for the report's download URL when Download report is clicked", async () => {
        const finished = run("COMPLETED", { reportFileId: "file-9" });
        const fetchMock = stubFetch({
            ...loggedIn,
            "GET executions/run-1": () => ok(finished),
            "GET executions/run-1/jobs": () => ok(emptyPage),
            "GET files/file-9/download": () => ok({ url: "http://localhost:9000/report.csv", expiresAt: "" }),
            "GET executions/run-1/stream": (init) => {
                const stream = eventStream(init);
                stream.send("snapshot", { execution: finished, jobs: [] });
                stream.close();
                return stream.response;
            },
        });
        renderApp("/runs/run-1");
        const user = userEvent.setup();

        await user.click(await screen.findByRole("button", { name: "Download report" }));

        await waitFor(() => expect(fetchMock.requests()).toContain("GET files/file-9/download"));
    });

    it("copies the run ID", async () => {
        const finished = run("COMPLETED");
        stubFetch({
            ...loggedIn,
            "GET executions/run-1": () => ok(finished),
            "GET executions/run-1/jobs": () => ok(emptyPage),
            "GET executions/run-1/stream": (init) => {
                const stream = eventStream(init);
                stream.send("snapshot", { execution: finished, jobs: [] });
                stream.close();
                return stream.response;
            },
        });
        renderApp("/runs/run-1");
        const user = userEvent.setup();

        await user.click(await screen.findByRole("button", { name: "Copy run ID" }));

        expect(await navigator.clipboard.readText()).toBe("run-1");
    });

    it("shows not found for another user's run", async () => {
        stubFetch({
            ...loggedIn,
            "GET executions/run-1": () => fail(403),
            "GET executions/run-1/jobs": () => fail(403),
            "GET executions/run-1/stream": () => fail(403),
        });
        renderApp("/runs/run-1");

        const back = await screen.findByRole("link", { name: "Back to workflows" });
        expect(back.getAttribute("href")).toBe("/workflows");
        expect(screen.queryByRole("button", { name: "Cancel run" })).toBeNull();
        expect(screen.queryByRole("button", { name: "Retry" })).toBeNull();
    });
});
