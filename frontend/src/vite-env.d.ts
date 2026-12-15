interface ImportMetaEnv {
    readonly VITE_API_BASE_PATH?: string;
    readonly VITE_MAX_UPLOAD_SIZE_MB?: string;
}

interface ImportMeta {
    readonly env: ImportMetaEnv;
}
