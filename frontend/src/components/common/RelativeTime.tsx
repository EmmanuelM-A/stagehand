import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip.tsx";
import { formatRelativeTime, formatTimestamp } from "@/lib/dates.ts";

export default function RelativeTime({ value }: { value: string }) {
    return (
        <Tooltip>
            <TooltipTrigger render={<time dateTime={value} />}>
                {formatRelativeTime(value)}
            </TooltipTrigger>
            <TooltipContent>{formatTimestamp(value)}</TooltipContent>
        </Tooltip>
    );
}
