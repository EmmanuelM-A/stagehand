import { type ChangeEvent, type DragEvent, useRef, useState } from "react";
import { UploadIcon } from "lucide-react";
import type { StoredFile } from "@/api/types.ts";
import ErrorAlert from "@/components/common/ErrorAlert.tsx";
import { Button } from "@/components/ui/button.tsx";
import { settings } from "@/config";
import { useUploadFile } from "@/hooks/useFiles.ts";
import { cn } from "cn";
import { Spinner } from "@/components/ui/spinner.tsx";

const MAX_UPLOAD_MB = settings.files.MAX_UPLOAD_BYTES / (1024 * 1024);

function checkFile(file: File): string | null {
    if (!file.name.toLowerCase().endsWith(".csv")) return "Only .csv files can be uploaded.";
    if (file.size > settings.files.MAX_UPLOAD_BYTES) return `Files must be ${MAX_UPLOAD_MB} MB or smaller.`;

    return null;
}

/**
 * Checks the file in the browser before sending it, so a wrong type or size never reaches the gateway.
 */
export default function FileUpload({ onUploaded }: { onUploaded: (file: StoredFile) => void }) {
    const upload = useUploadFile();
    const inputRef = useRef<HTMLInputElement>(null);
    const [dragging, setDragging] = useState(false);
    const [fileError, setFileError] = useState<string | null>(null);

    function handleFile(file: File | undefined) {
        if (!file || upload.isPending) return;

        upload.reset();
        const error = checkFile(file);
        setFileError(error);

        if (error === null) upload.mutate(file, { onSuccess: onUploaded });
    }

    function handleDrop(event: DragEvent<HTMLDivElement>) {
        event.preventDefault();
        setDragging(false);
        handleFile(event.dataTransfer.files[0]);
    }

    function handleChange(event: ChangeEvent<HTMLInputElement>) {
        handleFile(event.target.files?.[0]);
        event.target.value = "";
    }

    return (
        <div className="flex flex-col gap-3">
            <div
                onDragOver={(event) => {
                    event.preventDefault();
                    setDragging(true);
                }}
                onDragLeave={() => setDragging(false)}
                onDrop={handleDrop}
                className={cn(
                    "flex flex-col items-center gap-3 rounded-lg border border-dashed px-4 py-8 text-center",
                    dragging && "border-primary bg-muted",
                )}
            >
                <UploadIcon aria-hidden className="size-6 text-muted-foreground" />
                <p className="text-sm text-muted-foreground">
                    {upload.isPending
                        ? `Uploading ${upload.variables.name}…`
                        : `Drop a CSV file here (up to ${MAX_UPLOAD_MB} MB), or`}
                </p>
                <Button variant="outline" disabled={upload.isPending} onClick={() => inputRef.current?.click()}>
                    {upload.isPending && <Spinner aria-hidden />}
                    Choose file
                </Button>
                <input
                    ref={inputRef}
                    type="file"
                    accept=".csv,text/csv"
                    aria-label="CSV file"
                    className="hidden"
                    onChange={handleChange}
                />
            </div>

            {fileError && <p role="alert" className="text-sm text-destructive">{fileError}</p>}
            {upload.error && <ErrorAlert error={upload.error} />}
        </div>
    );
}
