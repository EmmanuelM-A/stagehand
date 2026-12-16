import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { describe, expect, it, vi } from "vitest";
import { ApiError } from "@/api/client.ts";
import PageError from "@/components/common/PageError.tsx";

function renderPageError(error: unknown, onRetry = vi.fn()) {
    render(
        <MemoryRouter>
            <PageError error={error} backTo="/workflows" backLabel="Back to workflows" onRetry={onRetry} />
        </MemoryRouter>,
    );

    return onRetry;
}

describe("PageError", () => {
    it.each([400, 403, 404])("shows not found with a link back for a %i", (status) => {
        renderPageError(new ApiError("Failed", status, "ERROR", null));

        expect(screen.getByRole("link", { name: "Back to workflows" }).getAttribute("href")).toBe("/workflows");
        expect(screen.queryByRole("alert")).toBeNull();
        expect(screen.queryByRole("button", { name: "Retry" })).toBeNull();
    });

    it.each([
        ["a 500", new ApiError("Failed", 500, "ERROR", null)],
        ["a network error", new TypeError("Failed to fetch")],
    ])("shows the error with a working Retry for %s", async (_, error) => {
        const onRetry = renderPageError(error);

        expect(screen.getByRole("alert")).toBeTruthy();
        expect(screen.queryByRole("link", { name: "Back to workflows" })).toBeNull();

        await userEvent.setup().click(screen.getByRole("button", { name: "Retry" }));

        expect(onRetry).toHaveBeenCalledOnce();
    });
});
