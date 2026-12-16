import { expect, test } from "@playwright/test";
import { apiAs } from "./support/api.ts";
import { addStep, finishStep, saveWorkflow } from "./support/builder.ts";
import { registerInBrowser } from "./support/users.ts";

test("renaming and adding a step save together in one go", async ({ page, request }) => {
    const user = await registerInBrowser(page);
    const workflow = await (await apiAs(request, user)).createWorkflow("Original", [
        { stepType: "NOTIFY", config: {} },
    ]);

    await page.goto(`/workflows/${workflow.id}`);
    await expect(page.getByLabel("Name")).toHaveValue("Original");
    await page.getByLabel("Name").fill("Renamed");
    await finishStep(await addStep(page, "Send email"));
    await saveWorkflow(page);
    await expect(page.getByRole("alert")).toHaveCount(0);

    await page.reload();

    await expect(page.getByLabel("Name")).toHaveValue("Renamed");
    await expect(page.getByRole("button", { name: /Send email/ })).toHaveCount(2);
});

test("saving the same workflow in two tabs: the second gets the conflict, and Reload shows the first", async ({
    page,
    request,
}) => {
    const user = await registerInBrowser(page);
    const workflow = await (await apiAs(request, user)).createWorkflow("Shared", [
        { stepType: "NOTIFY", config: {} },
    ]);
    const secondTab = await page.context().newPage();

    await page.goto(`/workflows/${workflow.id}`);
    await expect(page.getByLabel("Name")).toHaveValue("Shared");
    await secondTab.goto(`/workflows/${workflow.id}`);
    await expect(secondTab.getByLabel("Name")).toHaveValue("Shared");

    await page.getByLabel("Name").fill("From the first tab");
    await saveWorkflow(page);

    await secondTab.getByLabel("Name").fill("From the second tab");
    await secondTab.getByRole("button", { name: "Save workflow" }).click();
    await secondTab.getByRole("button", { name: "Reload" }).click();

    await expect(secondTab.getByLabel("Name")).toHaveValue("From the first tab");
    await expect(secondTab.getByRole("button", { name: "Reload" })).toHaveCount(0);
});
