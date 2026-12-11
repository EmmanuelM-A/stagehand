import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { describe, expect, it } from "vitest";
import ConfirmDialog from "@/components/common/ConfirmDialog.tsx";

function DialogWithOutsideButton() {
    const [open, setOpen] = useState(true);

    return (
        <>
            <button type="button">Outside</button>
            <ConfirmDialog
                open={open}
                onOpenChange={setOpen}
                title="Delete workflow?"
                description="This can't be undone."
                confirmLabel="Delete"
                onConfirm={() => {}}
            />
        </>
    );
}

describe("ConfirmDialog", () => {
    it("keeps focus inside the dialog while tabbing", async () => {
        render(<DialogWithOutsideButton />);
        const user = userEvent.setup();
        const dialog = await screen.findByRole("alertdialog");
        // The portal also holds Base UI's focus guards, which hand focus back to the dialog.
        const portal = dialog.parentElement!;

        for (let i = 0; i < 6; i++) {
            await user.tab();
            expect(portal.contains(document.activeElement)).toBe(true);
        }
    });

    it("closes on Escape", async () => {
        render(<DialogWithOutsideButton />);
        const user = userEvent.setup();
        await screen.findByRole("alertdialog");

        await user.keyboard("{Escape}");

        await waitFor(() => expect(screen.queryByRole("alertdialog")).toBeNull());
    });
});
