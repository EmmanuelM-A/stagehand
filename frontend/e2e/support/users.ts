import { randomUUID } from "node:crypto";
import { expect, type APIRequestContext, type Page } from "@playwright/test";

export interface TestUser {
    email: string;
    password: string;
}

export function newUser(): TestUser {
    return { email: `e2e-${randomUUID().slice(0, 8)}@example.com`, password: "Passw0rd!" };
}

export async function registerInBrowser(page: Page): Promise<TestUser> {
    const user = newUser();

    await page.goto("/register");
    await page.getByLabel("Email").fill(user.email);
    await page.getByLabel("Password").fill(user.password);
    await page.getByRole("button", { name: "Create account" }).click();
    await expect(page).toHaveURL("/workflows");

    return user;
}

export async function registerWithApi(request: APIRequestContext): Promise<TestUser> {
    const user = newUser();
    await expect(await request.post("/api/v1/auth/register", { data: user })).toBeOK();

    return user;
}

export async function logInInBrowser(page: Page, user: TestUser) {
    await page.getByLabel("Email").fill(user.email);
    await page.getByLabel("Password").fill(user.password);
    await page.getByRole("button", { name: "Log in" }).click();
}
