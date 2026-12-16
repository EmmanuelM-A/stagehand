import { type SubmitEvent, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router";
import { z } from "zod";
import { ApiError } from "@/api/client.ts";
import { nextSearch } from "@/auth/nextSearch.ts";
import { safeNextPath } from "@/auth/safeNextPath.ts";
import { useAuth } from "@/auth/useAuth.ts";
import { Button } from "@/components/ui/button.tsx";
import { Input } from "@/components/ui/input.tsx";
import { Label } from "@/components/ui/label.tsx";
import ErrorAlert from "@/components/common/ErrorAlert.tsx";
import { Spinner } from "@/components/ui/spinner.tsx";

const registerSchema = z.object({
    email: z.email("Email must be a valid email").max(255, "Email must be 255 characters or fewer"),
    password: z
        .string()
        .min(8, "Password must be between 8 and 20 characters")
        .max(20, "Password must be between 8 and 20 characters")
        .regex(
            /^(?=.*[A-Z])(?=.*[a-z])(?=.*\d)(?=.*[@$!%*?&])[A-Za-z\d@$!%*?&]+$/,
            "Password must contain at least one uppercase letter, one lowercase letter, "
            + "one digit and one of @$!%*?&, and no other characters",
        ),
});

type FieldErrors = Partial<Record<keyof z.infer<typeof registerSchema>, string>>;

export default function RegisterForm() {
    const { register } = useAuth();
    const navigate = useNavigate();
    const [searchParams] = useSearchParams();

    const [email, setEmail] = useState("");
    const [password, setPassword] = useState("");
    const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
    const [submitError, setSubmitError] = useState<unknown>(null);
    const [submitting, setSubmitting] = useState(false);

    async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
        event.preventDefault();
        setSubmitError(null);

        const parsed = registerSchema.safeParse({ email, password });
        if (!parsed.success) {
            const errors = z.flattenError(parsed.error).fieldErrors;
            setFieldErrors({ email: errors.email?.[0], password: errors.password?.[0] });
            return;
        }

        setFieldErrors({});
        setSubmitting(true);

        try {
            await register(parsed.data.email, parsed.data.password);
            void navigate(safeNextPath(searchParams.get("next"), "/workflows"), { replace: true });
        } catch (error) {
            setSubmitError(error);
            if (error instanceof ApiError) {
                setFieldErrors({ email: error.details?.email, password: error.details?.password });
            }
        } finally {
            setSubmitting(false);
        }
    }

    return (
        <form onSubmit={handleSubmit} noValidate className="flex w-full max-w-sm flex-col gap-4">
            <h1 className="text-2xl font-semibold">Create an account</h1>

            {submitError !== null && <ErrorAlert error={submitError} />}

            <div className="flex flex-col gap-2">
                <Label htmlFor="register-email">Email</Label>
                <Input
                    id="register-email"
                    type="email"
                    autoComplete="email"
                    value={email}
                    onChange={event => setEmail(event.target.value)}
                    aria-invalid={fieldErrors.email !== undefined}
                    aria-describedby={fieldErrors.email ? "register-email-error" : undefined}
                />
                {fieldErrors.email && (
                    <p id="register-email-error" className="text-sm text-destructive">{fieldErrors.email}</p>
                )}
            </div>

            <div className="flex flex-col gap-2">
                <Label htmlFor="register-password">Password</Label>
                <Input
                    id="register-password"
                    type="password"
                    autoComplete="new-password"
                    value={password}
                    onChange={event => setPassword(event.target.value)}
                    aria-invalid={fieldErrors.password !== undefined}
                    aria-describedby="register-password-hint"
                />
                <p
                    id="register-password-hint"
                    className={fieldErrors.password ? "text-sm text-destructive" : "text-sm text-muted-foreground"}
                >
                    {fieldErrors.password
                        ?? "8–20 characters, with an uppercase letter, a lowercase letter, a digit and one of @$!%*?&."}
                </p>
            </div>

            <Button type="submit" disabled={submitting}>
                {submitting && <Spinner aria-hidden />}
                {submitting ? "Creating account…" : "Create account"}
            </Button>

            <p className="text-sm text-muted-foreground">
                Already have an account?
                {" "}
                <Link to={{ pathname: "/login", search: nextSearch(searchParams.get("next")) }} className="underline">Log in</Link>
            </p>
        </form>
    );
}
