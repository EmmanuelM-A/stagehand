import { expect, test } from "@playwright/test";
import { apiAs } from "./support/api.ts";
import { registerInBrowser, registerWithApi } from "./support/users.ts";

test("another user's workflow and run show as not found", async ({ page, request }) => {
    const owner = await registerWithApi(request);
    const api = await apiAs(request, owner);
    const workflow = await api.createWorkflow("Owner's workflow", [{ stepType: "NOTIFY", config: {} }]);
    const run = await api.startRun(workflow.id);

    await registerInBrowser(page);

    for (const path of [`/runs/${run.id}`, `/workflows/${workflow.id}/runs`, `/workflows/${workflow.id}`]) {
        await page.goto(path);
        await expect(page.getByRole("link", { name: "Back to workflows" })).toBeVisible();
        await expect(page.getByText("Owner's workflow")).toHaveCount(0);
    }
});
