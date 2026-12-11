/**
 * Returns a safe next path for redirection. If the provided `next` path is valid (starts with a single slash and
 * does not start with double slashes), it will be returned. Otherwise, the `fallback` path will be returned.
 *
 * @param next The next path to validate.
 * @param fallback The fallback path to use if the next path is invalid.
 *
 * @returns The validated next path or the fallback path.
 */
export function safeNextPath(next: string | null, fallback: string): string {
    return next?.startsWith("/") && !next.startsWith("//") ? next : fallback;
}
