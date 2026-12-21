import { fileURLToPath } from "node:url";
import { expect, test } from "@playwright/test";
import { SAMPLE_CSV } from "./support/api.ts";
import { addOperation, addStep, addTags, finishStep, saveWorkflow } from "./support/builder.ts";
import { registerInBrowser } from "./support/users.ts";

test("full journey: upload a CSV, build all four steps, run it live and download the report", async ({
    page,
    request,
}) => {
    await registerInBrowser(page);

    await page.getByRole("link", { name: "Files" }).click();
    await page.locator("input[type=file]").setInputFiles(fileURLToPath(SAMPLE_CSV));
    await expect(page.getByRole("cell", { name: "products.csv" })).toBeVisible();

    await page.goto("/workflows/new");
    await page.getByLabel("Name").fill("Sales by product type");

    let dialog = await addStep(page, "Validate CSV");
    await addTags(dialog.getByLabel("Required columns"), "id, date, amount");
    await finishStep(dialog);

    dialog = await addStep(page, "Transform");
    await addOperation(page, dialog, "Trim");
    await addOperation(page, dialog, "Rename column");
    await dialog.getByLabel("From", { exact: true }).fill("qty");
    await dialog.getByLabel("To", { exact: true }).fill("quantity");
    await addOperation(page, dialog, "Filter rows");
    await dialog.getByLabel("Column", { exact: true }).fill("payment_status");
    await dialog.getByLabel("Equals", { exact: true }).fill("PAID");
    await finishStep(dialog);

    dialog = await addStep(page, "Build report");
    await dialog.getByLabel("Group by (optional)").fill("product_type");
    await addTags(dialog.getByLabel("Sum columns"), "quantity, amount");
    await finishStep(dialog);

    dialog = await addStep(page, "Send email");
    await dialog.getByLabel("Message (optional)").fill("The sales report is ready");
    await finishStep(dialog);

    await saveWorkflow(page);
    await expect(page).toHaveURL(/\/workflows\/[0-9a-f-]{36}$/);

    await page.goto(`${new URL(page.url()).pathname}/runs`);
    await page.getByRole("button", { name: "Run", exact: true }).click();
    const startDialog = page.getByRole("dialog");
    await startDialog.getByRole("radio", { name: /products\.csv/ }).check();
    await startDialog.getByRole("button", { name: "Start run" }).click();
    await expect(page).toHaveURL(/\/runs\/[0-9a-f-]{36}$/);

    // The run and its four jobs, updated by the stream without a reload.
    await expect(page.getByText("Completed", { exact: true })).toHaveCount(5, { timeout: 30_000 });

    const download = page.waitForRequest(request => request.url().includes("X-Amz-Signature"));
    await page.getByRole("button", { name: "Download report" }).click();
    const report = await request.get((await download).url());
    await expect(report).toBeOK();
    expect(await report.text()).toContain("product_type");

    await page.goto("/files");
    await expect(page.getByRole("cell", { name: "report.csv" })).toBeVisible();
});
