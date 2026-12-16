import { expect, test } from "@playwright/test";
import { apiAs } from "./support/api.ts";
import { saveWorkflow } from "./support/builder.ts";
import { registerInBrowser } from "./support/users.ts";

test("a CSV missing a required column fails the run, and retrying after the steps changed offers a new run", async ({
    page,
    request,
}) => {
    const user = await registerInBrowser(page);
    const api = await apiAs(request, user);
    const file = await api.uploadSampleCsv();
    const workflow = await api.createWorkflow("Needs a discount column", [
        { stepType: "VALIDATE", config: { requiredColumns: ["discount"] } },
        { stepType: "NOTIFY", config: {} },
    ]);
    const run = await api.startRun(workflow.id, file.id);

    await page.goto(`/runs/${run.id}`);
    await expect(page.getByRole("button", { name: "Retry from failed step" })).toBeVisible({ timeout: 30_000 });
    await expect(page.locator("details[open] pre")).toBeVisible();

    await page.goto(`/workflows/${workflow.id}`);
    await expect(page.getByLabel("Name")).toHaveValue("Needs a discount column");
    await page.getByRole("button", { name: "Remove step 2" }).click();
    await saveWorkflow(page);

    // The run's jobs still read correctly after their step was archived.
    await page.goto(`/runs/${run.id}`);
    await expect(page.getByText("Validate CSV")).toBeVisible();
    await expect(page.getByText("Send email")).toBeVisible();

    await page.getByRole("button", { name: "Retry from failed step" }).click();
    await expect(page.getByRole("button", { name: "Start a new run" })).toBeVisible();
    expect(await api.runStatus(run.id)).toBe("FAILED");
});
