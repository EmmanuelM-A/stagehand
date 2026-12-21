import { expect, test } from "@playwright/test";
import { addStep, finishStep, saveWorkflow } from "./support/builder.ts";
import { runLinkFromEmail } from "./support/mailpit.ts";
import { registerInBrowser } from "./support/users.ts";

test("a NOTIFY-only workflow starts with just a confirm, and its email links to the run page", async ({
    page,
    request,
}) => {
    const user = await registerInBrowser(page);

    await page.goto("/workflows/new");
    await page.getByLabel("Name").fill("Ping");
    await finishStep(await addStep(page, "Send email"));
    await saveWorkflow(page);
    await expect(page).toHaveURL(/\/workflows\/[0-9a-f-]{36}$/);

    await page.goto(`${new URL(page.url()).pathname}/runs`);
    await page.getByRole("button", { name: "Run", exact: true }).click();
    const startDialog = page.getByRole("dialog");
    await expect(startDialog.getByRole("button", { name: "Start run" })).toBeEnabled();
    await expect(startDialog.getByRole("radio")).toHaveCount(0);
    await startDialog.getByRole("button", { name: "Start run" }).click();

    await expect(page).toHaveURL(/\/runs\/[0-9a-f-]{36}$/);
    const runPath = new URL(page.url()).pathname;
    await expect(page.getByText("Completed", { exact: true })).toHaveCount(2, { timeout: 30_000 });

    const link = await runLinkFromEmail(request, user.email);
    expect(new URL(link).pathname).toBe(runPath);

    await page.goto(link);
    await expect(page).toHaveURL(runPath);
    await expect(page.getByRole("link", { name: "Ping" })).toBeVisible();
});
