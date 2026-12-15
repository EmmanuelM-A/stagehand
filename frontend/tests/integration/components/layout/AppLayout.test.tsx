import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { api, ApiError } from "@/api/client.ts";
import { emptyPage, fail, ok, stubFetch, testUser } from "../../../support/api.ts";
import { renderApp } from "../../../support/render-app.tsx";

describe("AppLayout", () => {
    it("returns to /login on logout, and protected requests fail until the next login", async () => {
        let loggedIn = true;
        stubFetch({
            "POST auth/refresh-token": () => (loggedIn ? ok({ accessToken: "token-1" }) : fail(401)),
            "GET auth/me": () => ok(testUser),
            "POST auth/logout": () => {
                loggedIn = false;
                return ok(null);
            },
            "GET workflows": init => (new Headers(init.headers).has("Authorization") ? ok(emptyPage) : fail(401)),
        });
        const router = renderApp("/workflows");

        await userEvent.click(await screen.findByRole("button", { name: "Log out" }));

        await waitFor(() => expect(router.state.location.pathname).toBe("/login"));
        expect(router.state.location.search).toBe("");

        const error = await api.get("workflows").catch((caught: unknown) => caught);
        expect(error).toBeInstanceOf(ApiError);
        expect((error as ApiError).status).toBe(401);
    });
});
