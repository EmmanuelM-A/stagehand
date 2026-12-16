import { Skeleton } from "@/components/ui/skeleton.tsx";

interface TableSkeletonProps {
    label: string;
    rows?: number;
}

export default function TableSkeleton({ label, rows = 5 }: TableSkeletonProps) {
    return (
        <div role="status" className="flex flex-col gap-2">
            <span className="sr-only">{label}</span>
            {Array.from({ length: rows }, (_, i) => <Skeleton key={i} className="h-10 w-full" />)}
        </div>
    );
}
