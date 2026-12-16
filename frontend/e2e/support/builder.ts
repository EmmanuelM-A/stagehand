import { expect, type Locator, type Page } from "@playwright/test";

export async function addStep(page: Page, label: string): Promise<Locator> {
    await page.getByRole("button", { name: "Add step" }).click();
    await page.getByRole("menuitem", { name: label }).click();
    const dialog = page.getByRole("dialog");
    await expect(dialog).toBeVisible();

    return dialog;
}

export async function addOperation(page: Page, dialog: Locator, label: string) {
    await dialog.getByRole("button", { name: "Add operation" }).click();
    await page.getByRole("menuitem", { name: label }).click();
}

export async function addTags(input: Locator, tags: string) {
    await input.pressSequentially(tags);
    await input.press("Enter");
}

export async function finishStep(dialog: Locator) {
    await dialog.getByRole("button", { name: "Done" }).click();
    await expect(dialog).toBeHidden();
}

export async function saveWorkflow(page: Page) {
    await page.getByRole("button", { name: "Save workflow" }).click();
    await expect(page.getByText("Workflow saved")).toBeVisible();
}
