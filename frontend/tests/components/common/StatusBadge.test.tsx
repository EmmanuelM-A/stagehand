import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import type { RunStatus } from "@/api/types.ts";
import StatusBadge from "@/components/common/StatusBadge.tsx";

const LABELS: Record<RunStatus, string> = {
    PENDING: "Pending",
    RUNNING: "Running",
    COMPLETED: "Completed",
    FAILED: "Failed",
    CANCELLED: "Cancelled",
};

describe("StatusBadge", () => {
    it.each(Object.entries(LABELS))("shows the %s status as text", (status, label) => {
        render(<StatusBadge status={status as RunStatus} />);

        expect(screen.getByText(label)).toBeTruthy();
    });
});
