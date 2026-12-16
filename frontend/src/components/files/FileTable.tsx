import { toast } from "sonner";
import { ApiError } from "@/api/client.ts";
import type { StoredFile } from "@/api/types.ts";
import RelativeTime from "@/components/common/RelativeTime.tsx";
import { Button } from "@/components/ui/button.tsx";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table.tsx";
import { useDownloadUrl } from "@/hooks/useFiles.ts";
import { Spinner } from "@/components/ui/spinner.tsx";

export default function FileTable({ files }: { files: StoredFile[] }) {
    const downloadUrl = useDownloadUrl();

    function handleDownload(fileId: string) {
        downloadUrl.mutate(fileId, {
            onSuccess: ({ url }) => window.location.assign(url),
            onError: error => toast.error(
                error instanceof ApiError ? error.message : "Something went wrong. Please try again.",
            ),
        });
    }

    return (
        <Table>
            <TableHeader>
                <TableRow>
                    <TableHead>Name</TableHead>
                    <TableHead>Uploaded</TableHead>
                    <TableHead className="text-right">Actions</TableHead>
                </TableRow>
            </TableHeader>
            <TableBody>
                {files.map((file) => {
                    const preparing = downloadUrl.isPending && downloadUrl.variables === file.id;

                    return (
                        <TableRow key={file.id}>
                            <TableCell className="font-medium">{file.originalFilename}</TableCell>
                            <TableCell className="text-muted-foreground">
                                <RelativeTime value={file.uploadedAt} />
                            </TableCell>
                            <TableCell className="text-right">
                                <Button
                                    variant="outline"
                                    size="sm"
                                    disabled={preparing}
                                    onClick={() => handleDownload(file.id)}
                                >
                                    {preparing && <Spinner aria-hidden />}
                                    {preparing ? "Preparing…" : "Download"}
                                </Button>
                            </TableCell>
                        </TableRow>
                    );
                })}
            </TableBody>
        </Table>
    );
}
