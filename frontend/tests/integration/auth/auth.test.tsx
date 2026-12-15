import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { me } from "@/api/auth.ts";
import { queryClient } from "@/lib/queryClient.ts";
import { emptyPage, fail, ok, stubFetch, testUser } from "../../support/api.ts";
import { renderApp } from "../../support/render-app.tsx";

const PASSWORD = "Passw0rd!";

describe("authentication", () => {
    it("rejects a weak password on /register before sending anything", async () => {
        const fetchMock = stubFetch({ "POST auth/refresh-token": () => fail(401) });
        renderApp("/register");
        const user = userEvent.setup();

        await user.type(await screen.findByLabelText("Email"), testUser.email);
        await user.type(screen.getByLabelText("Password"), "weak");
        await user.click(screen.getByRole("button", { name: "Create account" }));

        expect(screen.getByLabelText("Password").getAttribute("aria-invalid")).toBe("true");
        expect(fetchMock.requests()).toEqual(["POST auth/refresh-token"]);
    });

    it("logs in after registering and sends the token on later requests", async () => {
        const fetchMock = stubFetch({
            "POST auth/refresh-token": () => fail(401),
            "POST auth/register": () => ok(testUser, 201),
            "POST auth/login": () => ok({ user: testUser, accessToken: "token-1" }),
            "GET auth/me": () => ok(testUser),
        });
        const router = renderApp("/register");
        const user = userEvent.setup();

        await user.type(await screen.findByLabelText("Email"), testUser.email);
        await user.type(screen.getByLabelText("Password"), PASSWORD);
        await user.click(screen.getByRole("button", { name: "Create account" }));

        await waitFor(() => expect(router.state.location.pathname).toBe("/workflows"));
        await me();
        expect(fetchMock.authorization(fetchMock.requests().length - 1)).toBe("Bearer token-1");
    });

    it("keeps the session on reload without showing the login page", async () => {
        const fetchMock = stubFetch({
            "POST auth/refresh-token": () => ok({ accessToken: "token-1" }),
            "GET auth/me": () => ok(testUser),
            "GET workflows": () => ok(emptyPage),
        });
        const router = renderApp("/workflows");
        const visited: string[] = [];
        router.subscribe(state => visited.push(state.location.pathname));

        await screen.findByText("No workflows yet");

        expect(fetchMock.requests()).toEqual(["POST auth/refresh-token", "GET auth/me", "GET workflows"]);
        expect(visited).not.toContain("/login");
    });

    it("sends a logged-out user to login and back to the page they opened", async () => {
        stubFetch({
            "POST auth/refresh-token": () => fail(401),
            "POST auth/login": () => ok({ user: testUser, accessToken: "token-1" }),
            "GET files": () => ok(emptyPage),
        });
        const router = renderApp("/files");
        const user = userEvent.setup();

        await waitFor(() => expect(router.state.location.pathname).toBe("/login"));
        expect(router.state.location.search).toBe("?next=/files");

        await user.type(screen.getByLabelText("Email"), testUser.email);
        await user.type(screen.getByLabelText("Password"), PASSWORD);
        await user.click(screen.getByRole("button", { name: "Log in" }));

        expect(await screen.findByRole("heading", { name: "Files" })).toBeTruthy();
        expect(router.state.location.pathname).toBe("/files");
    });

    it("doesn't show the previous user's pages or data after logout", async () => {
        stubFetch({
            "POST auth/refresh-token": () => ok({ accessToken: "token-1" }),
            "GET auth/me": () => ok(testUser),
            "POST auth/logout": () => ok(null),
            "GET workflows": () => ok(emptyPage),
        });
        const router = renderApp("/files", "/workflows");
        const user = userEvent.setup();

        await screen.findByText("No workflows yet");
        queryClient.setQueryData(["workflows"], [{ id: "workflow-1" }]);

        await user.click(screen.getByRole("button", { name: "Log out" }));
        await waitFor(() => expect(router.state.location.pathname).toBe("/login"));
        expect(queryClient.getQueryData(["workflows"])).toBeUndefined();

        await act(() => router.navigate(-1));

        expect(router.state.location.pathname).toBe("/login");
        expect(screen.queryByRole("heading", { name: "Files" })).toBeNull();
    });
});
