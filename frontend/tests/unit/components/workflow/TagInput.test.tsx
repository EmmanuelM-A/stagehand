import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { describe, expect, it } from "vitest";
import TagInput from "@/components/workflow/TagInput.tsx";

function Harness({ initial = [] }: { initial?: string[] }) {
    const [value, setValue] = useState(initial);

    return (
        <>
            <label htmlFor="columns">Columns</label>
            <TagInput id="columns" value={value} onChange={setValue} />
            <button type="button">Elsewhere</button>
        </>
    );
}

function chips() {
    return screen.queryAllByRole("listitem").map(item => item.textContent);
}

describe("TagInput", () => {
    it("turns a pasted comma-separated list into one chip per entry", async () => {
        render(<Harness />);
        const user = userEvent.setup();

        await user.click(screen.getByLabelText("Columns"));
        await user.paste("id, date ,amount");
        await user.keyboard("{Enter}");

        expect(chips()).toEqual(["id", "date", "amount"]);
        expect(screen.getByLabelText<HTMLInputElement>("Columns").value).toBe("");
    });

    it("skips blank entries and duplicates, in the pasted text and against existing chips", async () => {
        render(<Harness initial={["id"]} />);
        const user = userEvent.setup();

        await user.click(screen.getByLabelText("Columns"));
        await user.paste(" , id, date,, date ,");
        await user.keyboard("{Enter}");

        expect(chips()).toEqual(["id", "date"]);
    });

    it("commits typed text on a comma and on leaving the box", async () => {
        render(<Harness />);
        const user = userEvent.setup();

        await user.type(screen.getByLabelText("Columns"), "date,amount");
        await user.click(screen.getByRole("button", { name: "Elsewhere" }));

        expect(chips()).toEqual(["date", "amount"]);
    });

    it("removes the last chip on Backspace in an empty box", async () => {
        render(<Harness initial={["id", "date"]} />);
        const user = userEvent.setup();

        await user.click(screen.getByLabelText("Columns"));
        await user.keyboard("{Backspace}");

        expect(chips()).toEqual(["id"]);
    });
});
