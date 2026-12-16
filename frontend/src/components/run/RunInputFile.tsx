import { useFile } from "@/hooks/useFiles.ts";

export default function RunInputFile({ fileId }: { fileId: string }) {
    const file = useFile(fileId);

    if (file.error) return <>Unavailable</>;
    if (!file.data) return <>Loading…</>;

    return <>{file.data.originalFilename}</>;
}
