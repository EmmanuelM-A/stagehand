import type { DownloadUrl, Page, PageParams, StoredFile } from "@/api/types.ts";
import { api } from "@/api/client.ts";

export async function uploadFile(file: File): Promise<StoredFile> {
    const form = new FormData();
    form.append("file", file);

    return api.post<StoredFile>("files", form);
}

export async function listFiles(params?: PageParams): Promise<Page<StoredFile>> {
    return api.get<Page<StoredFile>>("files", { query: params });
}

export async function getFile(fileId: string): Promise<StoredFile> {
    return api.get<StoredFile>(`files/${fileId}`);
}

export async function getDownloadUrl(fileId: string): Promise<DownloadUrl> {
    return api.get<DownloadUrl>(`files/${fileId}/download`);
}
