import { useState } from "react";
import ErrorAlert from "@/components/common/ErrorAlert.tsx";
import RelativeTime from "@/components/common/RelativeTime.tsx";
import { Input } from "@/components/ui/input.tsx";
import { useFiles } from "@/hooks/useFiles.ts";
import { cn } from "cn";
import TableSkeleton from "@/components/common/TableSkeleton.tsx";

const PICKER_SIZE = 100;

interface FilePickerProps {
    selectedId: string | null;
    onSelect: (fileId: string) => void;
}

/**
 * Lists the newest files (the backend orders them newest first) and filters them by name in the browser.
 */
export default function FilePicker({ selectedId, onSelect }: FilePickerProps) {
    const { data, error, isPending, refetch } = useFiles({ page: 0, size: PICKER_SIZE });
    const [search, setSearch] = useState("");

    const files = (data?.content ?? []).filter(file =>
        file.originalFilename.toLowerCase().includes(search.trim().toLowerCase()));

    return (
        <div className="flex flex-col gap-2">
            <Input
                type="search"
                aria-label="Search files"
                placeholder="Search files"
                value={search}
                onChange={event => setSearch(event.target.value)}
            />

            {isPending && <TableSkeleton label="Loading files…" rows={3} />}

            {error && <ErrorAlert error={error} onRetry={() => void refetch()} />}

            {data && files.length === 0 && (
                <p className="text-sm text-muted-foreground">
                    {data.content.length === 0 ? "No files yet. Upload one below." : "No files match your search."}
                </p>
            )}

            {files.length > 0 && (
                <div role="radiogroup" aria-label="Files" className="flex max-h-56 flex-col gap-1 overflow-y-auto">
                    {files.map(file => (
                        <label
                            key={file.id}
                            className={cn(
                                "flex cursor-pointer items-center gap-3 rounded-md border px-3 py-2 text-sm",
                                selectedId === file.id ? "border-primary bg-muted" : "hover:bg-muted",
                            )}
                        >
                            <input
                                type="radio"
                                name="run-file"
                                value={file.id}
                                checked={selectedId === file.id}
                                onChange={() => onSelect(file.id)}
                            />
                            <span className="flex-1 truncate font-medium">{file.originalFilename}</span>
                            <span className="text-muted-foreground"><RelativeTime value={file.uploadedAt} /></span>
                        </label>
                    ))}
                </div>
            )}
        </div>
    );
}
