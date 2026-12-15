import { screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { fail, stubFetch } from "../../support/api.ts";
import { renderApp } from "../../support/render-app.tsx";

describe("NotFoundPage", () => {
    it("shows for an unknown URL", async () => {
        stubFetch({ "POST auth/refresh-token": () => fail(401) });
        renderApp("/does-not-exist");

        expect(await screen.findByRole("heading", { name: "Page not found" })).toBeTruthy();
        expect(screen.getByRole("link", { name: "Go home" }).getAttribute("href")).toBe("/");
    });
});
