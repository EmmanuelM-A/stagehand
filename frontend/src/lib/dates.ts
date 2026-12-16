const relativeFormat = new Intl.RelativeTimeFormat("en", { numeric: "auto" });
const timestampFormat = new Intl.DateTimeFormat("en", { dateStyle: "medium", timeStyle: "medium" });

const UNITS: [Intl.RelativeTimeFormatUnit, number][] = [
    ["year", 365 * 24 * 60 * 60],
    ["month", 30 * 24 * 60 * 60],
    ["week", 7 * 24 * 60 * 60],
    ["day", 24 * 60 * 60],
    ["hour", 60 * 60],
    ["minute", 60],
];

export function formatRelativeTime(value: string | Date, now: Date = new Date()): string {
    const seconds = Math.round((new Date(value).getTime() - now.getTime()) / 1000);

    for (const [unit, unitSeconds] of UNITS) {
        if (Math.abs(seconds) >= unitSeconds) {
            return relativeFormat.format(Math.trunc(seconds / unitSeconds), unit);
        }
    }

    return relativeFormat.format(0, "second");
}

export function formatTimestamp(value: string | Date): string {
    return timestampFormat.format(new Date(value));
}

export function formatDuration(milliseconds: number): string {
    const totalSeconds = Math.max(0, Math.floor(milliseconds / 1000));
    const hours = Math.floor(totalSeconds / 3600);
    const minutes = Math.floor((totalSeconds % 3600) / 60);
    const seconds = totalSeconds % 60;

    if (hours > 0) return `${hours}h ${minutes}m`;
    if (minutes > 0) return `${minutes}m ${seconds}s`;

    return `${seconds}s`;
}

export function formatElapsed(startedAt: string | null, finishedAt: string | null): string {
    if (!startedAt || !finishedAt) return "—";

    return formatDuration(new Date(finishedAt).getTime() - new Date(startedAt).getTime());
}
