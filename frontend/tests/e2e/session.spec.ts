import { expect, test } from "@playwright/test";
import { apiAs } from "./support/api.ts";
import { logInInBrowser, registerInBrowser } from "./support/users.ts";

test("reloading a protected page keeps you logged in", async ({ page }) => {
    await registerInBrowser(page);
    await page.goto("/files");
    await expect(page.getByRole("heading", { name: "Files" })).toBeVisible();

    await page.reload();

    await expect(page).toHaveURL("/files");
    await expect(page.getByRole("heading", { name: "Files" })).toBeVisible();
    await expect(page.getByRole("button", { name: "Log in" })).toHaveCount(0);
});

test("opening a run while logged out goes to login, then back to the run", async ({ page, request }) => {
    const user = await registerInBrowser(page);
    const api = await apiAs(request, user);
    const workflow = await api.createWorkflow("Ping", [{ stepType: "NOTIFY", config: {} }]);
    const run = await api.startRun(workflow.id);

    await page.getByRole("button", { name: "Log out" }).click();
    await expect(page).toHaveURL("/login");

    await page.goto(`/runs/${run.id}`);
    await expect(page).toHaveURL(/\/login\?next=/);

    await logInInBrowser(page, user);

    await expect(page).toHaveURL(`/runs/${run.id}`);
    await expect(page.getByRole("link", { name: "Ping" })).toBeVisible();
});
