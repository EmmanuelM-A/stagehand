import type { Page } from "@/api/types.ts";
import { Button } from "@/components/ui/button.tsx";

interface PaginationProps {
    page: Page<unknown>;
    onPageChange: (page: number) => void;
}

export default function Pagination({ page, onPageChange }: PaginationProps) {
    const { number, totalPages } = page.page;

    if (totalPages <= 1) return null;

    return (
        <nav aria-label="Pagination" className="flex items-center justify-between gap-4 text-sm">
            <Button variant="outline" size="sm" disabled={number === 0} onClick={() => onPageChange(number - 1)}>
                Previous
            </Button>
            <span className="text-muted-foreground">{`Page ${number + 1} of ${totalPages}`}</span>
            <Button
                variant="outline"
                size="sm"
                disabled={number >= totalPages - 1}
                onClick={() => onPageChange(number + 1)}
            >
                Next
            </Button>
        </nav>
    );
}
