import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { getDownloadUrl, getFile, listFiles, uploadFile } from "@/api/files.ts";
import { queryKeys } from "@/api/queryKeys.ts";
import type { PageParams } from "@/api/types.ts";

export function useFiles(params?: PageParams) {
    return useQuery({
        queryKey: queryKeys.files.list(params),
        queryFn: () => listFiles(params),
        placeholderData: keepPreviousData,
    });
}

export function useFile(fileId: string) {
    return useQuery({
        queryKey: queryKeys.files.detail(fileId),
        queryFn: () => getFile(fileId),
    });
}

export function useUploadFile() {
    const queryClient = useQueryClient();

    return useMutation({
        mutationFn: (file: File) => uploadFile(file),
        onSuccess: (storedFile) => {
            queryClient.setQueryData(queryKeys.files.detail(storedFile.id), storedFile);
            return queryClient.invalidateQueries({ queryKey: queryKeys.files.lists() });
        },
    });
}

/**
 * Download URLs are presigned and expire, so they're fetched on demand instead of cached.
 */
export function useDownloadUrl() {
    return useMutation({
        mutationFn: (fileId: string) => getDownloadUrl(fileId),
    });
}
