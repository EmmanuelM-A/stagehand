import { useEffect } from "react";
import { useSearchParams } from "react-router";
import { FileSpreadsheetIcon } from "lucide-react";
import { toast } from "sonner";
import EmptyState from "@/components/common/EmptyState.tsx";
import ErrorAlert from "@/components/common/ErrorAlert.tsx";
import Pagination from "@/components/common/Pagination.tsx";
import FileTable from "@/components/files/FileTable.tsx";
import FileUpload from "@/components/files/FileUpload.tsx";
import { useFiles } from "@/hooks/useFiles.ts";
import TableSkeleton from "@/components/common/TableSkeleton.tsx";

const PAGE_SIZE = 10;

export default function FilesPage() {
    const [searchParams, setSearchParams] = useSearchParams();
    const pageIndex = Math.max(0, (Number(searchParams.get("page")) || 1) - 1);

    const { data, error, isPending, refetch } = useFiles({ page: pageIndex, size: PAGE_SIZE });

    function setPage(page: number) {
        setSearchParams(page === 0 ? {} : { page: String(page + 1) });
    }

    useEffect(() => {
        if (data && data.content.length === 0 && data.page.number > 0) {
            setSearchParams(
                data.page.totalPages > 1 ? { page: String(data.page.totalPages) } : {},
                { replace: true },
            );
        }
    }, [data, setSearchParams]);

    return (
        <div className="flex flex-col gap-6">
            <h1 className="text-2xl font-semibold">Files</h1>

            <FileUpload onUploaded={file => toast.success(`Uploaded ${file.originalFilename}`)} />

            {isPending && <TableSkeleton label="Loading files…" />}

            {error && <ErrorAlert error={error} onRetry={() => void refetch()} />}

            {data && data.page.totalElements === 0 && (
                <EmptyState icon={FileSpreadsheetIcon} message="No files yet. Upload a CSV to get started." />
            )}

            {data && data.content.length > 0 && (
                <>
                    <FileTable files={data.content} />
                    <Pagination page={data} onPageChange={setPage} />
                </>
            )}
        </div>
    );
}
