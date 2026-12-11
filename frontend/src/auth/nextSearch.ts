export function nextSearch(next: string | null): string {
    if (!next) return "";

    return `?next=${encodeURIComponent(next).replaceAll("%2F", "/")}`;
}
