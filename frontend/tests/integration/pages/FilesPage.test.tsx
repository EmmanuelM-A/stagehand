import { fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { emptyPage, ok, page, stubFetch, testUser } from "../../support/api.ts";
import { renderApp } from "../../support/render-app.tsx";

const loggedIn = {
    "POST auth/refresh-token": () => ok({ accessToken: "token-1" }),
    "GET auth/me": () => ok(testUser),
};

function testFile(n: number) {
    return {
        id: `file-${n}`,
        userId: testUser.id,
        originalFilename: `file-${n}.csv`,
        contentType: "text/csv",
        uploadedAt: "2026-01-01T00:00:00Z",
    };
}

function csv(name: string, size?: number) {
    const file = new File(["id,amount\n1,10\n"], name, { type: name.endsWith(".csv") ? "text/csv" : "text/plain" });
    if (size !== undefined) Object.defineProperty(file, "size", { value: size });

    return file;
}

describe("FilesPage", () => {
    it("adds an uploaded CSV to the list without a manual refresh", async () => {
        let files: ReturnType<typeof testFile>[] = [];
        let uploaded: FormDataEntryValue | null = null;
        stubFetch({
            ...loggedIn,
            "GET files": () => ok(files.length > 0 ? page(files, 0, files.length) : emptyPage),
            "POST files": (init) => {
                uploaded = (init.body as FormData).get("file");
                files = [testFile(1)];
                return ok(files[0], 201);
            },
        });
        renderApp("/files");
        const user = userEvent.setup();

        await screen.findByText("No files yet. Upload a CSV to get started.");
        await user.upload(screen.getByLabelText("CSV file"), csv("file-1.csv"));

        expect(await screen.findByRole("cell", { name: "file-1.csv" })).toBeTruthy();
        expect((uploaded as File | null)?.name).toBe("file-1.csv");
    });

    it.each([
        ["a .txt file", csv("notes.txt")],
        ["a .csv file over 10 MB", csv("big.csv", 10 * 1024 * 1024 + 1)],
    ])("rejects %s in the browser without sending it", async (_, file) => {
        const fetchMock = stubFetch({ ...loggedIn, "GET files": () => ok(emptyPage) });
        renderApp("/files");
        const user = userEvent.setup({ applyAccept: false });

        await screen.findByText("No files yet. Upload a CSV to get started.");
        await user.upload(screen.getByLabelText("CSV file"), file);

        expect(screen.getByRole("alert")).toBeTruthy();
        expect(fetchMock.requests()).not.toContain("POST files");
    });

    it("rejects a dropped .txt file without sending it", async () => {
        const fetchMock = stubFetch({ ...loggedIn, "GET files": () => ok(emptyPage) });
        renderApp("/files");

        await screen.findByText("No files yet. Upload a CSV to get started.");
        fireEvent.drop(screen.getByRole("button", { name: "Choose file" }).parentElement!, {
            dataTransfer: { files: [csv("notes.txt")] },
        });

        expect(screen.getByRole("alert")).toBeTruthy();
        expect(fetchMock.requests()).not.toContain("POST files");
    });

    it("asks for the download URL only when Download is clicked", async () => {
        const fetchMock = stubFetch({
            ...loggedIn,
            "GET files": () => ok(page([testFile(1), testFile(2)], 0, 2)),
            "GET files/file-2/download": () => ok({ url: "http://localhost:9000/report.csv", expiresAt: "" }),
        });
        renderApp("/files");
        const user = userEvent.setup();

        await screen.findByRole("cell", { name: "file-2.csv" });
        expect(fetchMock.requests().filter(request => request.endsWith("/download"))).toEqual([]);

        const row = screen.getByRole("cell", { name: "file-2.csv" }).closest("tr")!;
        await user.click(within(row).getByRole("button", { name: "Download" }));

        await waitFor(() => expect(fetchMock.requests()).toContain("GET files/file-2/download"));
        expect(fetchMock.requests().filter(request => request.endsWith("/download"))).toHaveLength(1);
    });
});
