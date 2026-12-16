import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { emptyPage, fail, ok, stubFetch, testUser } from "../../support/api.ts";
import { renderApp } from "../../support/render-app.tsx";

async function logIn(password: string) {
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText("Email"), testUser.email);
    await user.type(screen.getByLabelText("Password"), password);
    await user.click(screen.getByRole("button", { name: "Log in" }));
}

describe("LoginPage", () => {
    it("shows the error and keeps the email when the credentials are wrong", async () => {
        stubFetch({
            "POST auth/refresh-token": () => fail(401),
            "POST auth/login": () => fail(401),
        });
        const router = renderApp("/login");

        await logIn("WrongPassw0rd!");

        expect(await screen.findByRole("alert")).toBeTruthy();
        expect(screen.getByLabelText<HTMLInputElement>("Email").value).toBe(testUser.email);
        expect(router.state.location.pathname).toBe("/login");
    });

    it("lands on the next page after logging in", async () => {
        stubFetch({
            "POST auth/refresh-token": () => fail(401),
            "POST auth/login": () => ok({ user: testUser, accessToken: "token-1" }),
            "GET files": () => ok(emptyPage),
        });
        const router = renderApp("/login?next=/files");

        await logIn("Passw0rd!");

        await screen.findByRole("heading", { name: "Files" });
        expect(router.state.location.pathname).toBe("/files");
    });

    it("redirects a logged-in user to /workflows", async () => {
        stubFetch({
            "POST auth/refresh-token": () => ok({ accessToken: "token-1" }),
            "GET auth/me": () => ok(testUser),
        });
        const router = renderApp("/login");

        await waitFor(() => expect(router.state.location.pathname).toBe("/workflows"));
        expect(screen.queryByRole("button", { name: "Log in" })).toBeNull();
    });

    it("shows the gateway's field errors under the inputs on a 400 and keeps the email", async () => {
        stubFetch({
            "POST auth/refresh-token": () => fail(401),
            "POST auth/login": () => fail(400, "VALIDATION_ERROR", { email: "Email is not valid" }),
        });
        renderApp("/login");

        await logIn("Passw0rd!");

        expect(await screen.findByRole("alert")).toBeTruthy();
        const email = screen.getByLabelText<HTMLInputElement>("Email");
        expect(email.getAttribute("aria-invalid")).toBe("true");
        expect(document.getElementById(email.getAttribute("aria-describedby")!)).toBeTruthy();
        expect(email.value).toBe(testUser.email);
    });
});
