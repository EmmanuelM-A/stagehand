import { ArrowDownIcon, ArrowUpIcon, PlusIcon, Trash2Icon } from "lucide-react";
import type { TransformConfig, TransformOperation } from "@/api/types.ts";
import { Button } from "@/components/ui/button.tsx";
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu.tsx";
import { Input } from "@/components/ui/input.tsx";
import ConfigField from "@/components/workflow/ConfigField.tsx";
import { type ConfigErrors, type ConfigFormProps, fieldError } from "@/components/workflow/step-config-schemas.ts";
import TagInput from "@/components/workflow/TagInput.tsx";

type Op = TransformOperation["op"];

const OPERATIONS: { op: Op; label: string; create: () => TransformOperation }[] = [
    { op: "trim", label: "Trim", create: () => ({ op: "trim" }) },
    { op: "renameColumn", label: "Rename column", create: () => ({ op: "renameColumn", from: "", to: "" }) },
    { op: "filterRows", label: "Filter rows", create: () => ({ op: "filterRows", column: "", equals: "" }) },
    { op: "selectColumns", label: "Select columns", create: () => ({ op: "selectColumns", columns: [] }) },
];

const LABELS = Object.fromEntries(OPERATIONS.map(({ op, label }) => [op, label])) as Record<Op, string>;

interface OperationFieldsProps {
    operation: TransformOperation;
    index: number;
    onChange: (operation: TransformOperation) => void;
    errors: ConfigErrors;
}

function OperationFields({ operation, index, onChange, errors }: OperationFieldsProps) {
    const id = (field: string) => `operation-${index}-${field}`;
    const error = (field: string) => fieldError(errors, `operations.${index}.${field}`);
    const describedBy = (field: string) => (error(field) ? `${id(field)}-error` : undefined);

    switch (operation.op) {
        case "trim":
            return <p className="text-sm text-muted-foreground">Trims whitespace from every value.</p>;
        case "renameColumn":
            return (
                <div className="grid grid-cols-2 gap-3">
                    <ConfigField id={id("from")} label="From" error={error("from")}>
                        <Input
                            id={id("from")}
                            value={operation.from}
                            onChange={event => onChange({ ...operation, from: event.target.value })}
                            aria-invalid={error("from") !== undefined}
                            aria-describedby={describedBy("from")}
                        />
                    </ConfigField>
                    <ConfigField id={id("to")} label="To" error={error("to")}>
                        <Input
                            id={id("to")}
                            value={operation.to}
                            onChange={event => onChange({ ...operation, to: event.target.value })}
                            aria-invalid={error("to") !== undefined}
                            aria-describedby={describedBy("to")}
                        />
                    </ConfigField>
                </div>
            );
        case "filterRows":
            return (
                <div className="grid grid-cols-2 gap-3">
                    <ConfigField id={id("column")} label="Column" error={error("column")}>
                        <Input
                            id={id("column")}
                            value={operation.column}
                            onChange={event => onChange({ ...operation, column: event.target.value })}
                            aria-invalid={error("column") !== undefined}
                            aria-describedby={describedBy("column")}
                        />
                    </ConfigField>
                    <ConfigField id={id("equals")} label="Equals" error={error("equals")}>
                        <Input
                            id={id("equals")}
                            value={operation.equals}
                            onChange={event => onChange({ ...operation, equals: event.target.value })}
                        />
                    </ConfigField>
                </div>
            );
        case "selectColumns":
            return (
                <ConfigField id={id("columns")} label="Columns" error={error("columns")}>
                    <TagInput
                        id={id("columns")}
                        value={operation.columns}
                        onChange={columns => onChange({ ...operation, columns })}
                        invalid={error("columns") !== undefined}
                        describedBy={describedBy("columns")}
                    />
                </ConfigField>
            );
    }
}

export default function TransformConfigForm({ config, onChange, errors }: ConfigFormProps<TransformConfig>) {
    const operations = config.operations ?? [];

    function setOperations(next: TransformOperation[]) {
        onChange({ ...config, operations: next });
    }

    function update(index: number, operation: TransformOperation) {
        setOperations(operations.map((other, i) => (i === index ? operation : other)));
    }

    function move(index: number, offset: -1 | 1) {
        const next = [...operations];
        [next[index], next[index + offset]] = [next[index + offset], next[index]];
        setOperations(next);
    }

    return (
        <div className="flex flex-col gap-3">
            {operations.length > 0 && (
                <ol className="flex flex-col gap-2">
                    {operations.map((operation, index) => (
                        <li key={index} className="flex flex-col gap-3 rounded-lg border p-3">
                            <div className="flex items-center gap-2">
                                <span className="flex-1 font-medium">{`${index + 1}. ${LABELS[operation.op]}`}</span>
                                <Button
                                    variant="ghost"
                                    size="icon-sm"
                                    aria-label={`Move operation ${index + 1} up`}
                                    disabled={index === 0}
                                    onClick={() => move(index, -1)}
                                >
                                    <ArrowUpIcon />
                                </Button>
                                <Button
                                    variant="ghost"
                                    size="icon-sm"
                                    aria-label={`Move operation ${index + 1} down`}
                                    disabled={index === operations.length - 1}
                                    onClick={() => move(index, 1)}
                                >
                                    <ArrowDownIcon />
                                </Button>
                                <Button
                                    variant="ghost"
                                    size="icon-sm"
                                    aria-label={`Remove operation ${index + 1}`}
                                    onClick={() => setOperations(operations.filter((_, i) => i !== index))}
                                >
                                    <Trash2Icon />
                                </Button>
                            </div>
                            <OperationFields
                                operation={operation}
                                index={index}
                                onChange={updated => update(index, updated)}
                                errors={errors}
                            />
                        </li>
                    ))}
                </ol>
            )}

            {errors.operations && <p className="text-sm text-destructive">{errors.operations}</p>}

            <DropdownMenu>
                <DropdownMenuTrigger render={<Button variant="outline" className="self-start" />}>
                    <PlusIcon />
                    Add operation
                </DropdownMenuTrigger>
                <DropdownMenuContent className="w-44">
                    {OPERATIONS.map(({ op, label, create }) => (
                        <DropdownMenuItem key={op} onClick={() => setOperations([...operations, create()])}>
                            {label}
                        </DropdownMenuItem>
                    ))}
                </DropdownMenuContent>
            </DropdownMenu>
        </div>
    );
}
