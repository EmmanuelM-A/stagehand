import { type KeyboardEvent, useState } from "react";
import { XIcon } from "lucide-react";
import { Badge } from "@/components/ui/badge.tsx";
import { Input } from "@/components/ui/input.tsx";

interface TagInputProps {
    id: string;
    value: string[];
    onChange: (value: string[]) => void;
    placeholder?: string;
    invalid?: boolean;
    describedBy?: string;
}

/**
 * Enter, comma or leaving the box turns the text into chips, split on commas so a pasted list becomes one chip
 * per entry. Backspace in an empty box removes the last chip.
 */
export default function TagInput({ id, value, onChange, placeholder, invalid, describedBy }: TagInputProps) {
    const [text, setText] = useState("");

    function commit() {
        const entries = text.split(",").map(entry => entry.trim()).filter(entry => entry !== "");
        setText("");

        const next = [...new Set([...value, ...entries])];
        if (next.length !== value.length) onChange(next);
    }

    function handleKeyDown(event: KeyboardEvent<HTMLInputElement>) {
        if (event.key === "Enter" || event.key === ",") {
            event.preventDefault();
            commit();
        } else if (event.key === "Backspace" && text === "" && value.length > 0) {
            onChange(value.slice(0, -1));
        }
    }

    return (
        <div className="flex flex-col gap-2">
            {value.length > 0 && (
                <ul className="flex flex-wrap gap-1.5">
                    {value.map(tag => (
                        <li key={tag}>
                            <Badge variant="secondary" className="gap-1 pr-1">
                                {tag}
                                <button
                                    type="button"
                                    aria-label={`Remove ${tag}`}
                                    onClick={() => onChange(value.filter(other => other !== tag))}
                                    className="rounded-sm hover:bg-foreground/10"
                                >
                                    <XIcon className="size-3" />
                                </button>
                            </Badge>
                        </li>
                    ))}
                </ul>
            )}
            <Input
                id={id}
                value={text}
                placeholder={placeholder}
                onChange={event => setText(event.target.value)}
                onKeyDown={handleKeyDown}
                onBlur={commit}
                aria-invalid={invalid}
                aria-describedby={describedBy}
            />
        </div>
    );
}
