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

const loginSchema = z.object({
    email: z.email("Email must be a valid email"),
    password: z.string().min(1, "Password is required"),
});

type FieldErrors = Partial<Record<keyof z.infer<typeof loginSchema>, string>>;

export default function LoginForm() {
    const { login } = useAuth();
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

        const parsed = loginSchema.safeParse({ email, password });
        if (!parsed.success) {
            const errors = z.flattenError(parsed.error).fieldErrors;
            setFieldErrors({ email: errors.email?.[0], password: errors.password?.[0] });
            return;
        }

        setFieldErrors({});
        setSubmitting(true);

        try {
            await login(parsed.data.email, parsed.data.password);
            void navigate(safeNextPath(searchParams.get("next"), "/workflows"), { replace: true });
        } catch (error) {
            setSubmitError(error);
            if (error instanceof ApiError) {
                setFieldErrors({ email: error.details?.email, password: error.details?.password });
            }
            setPassword("");
        } finally {
            setSubmitting(false);
        }
    }

    return (
        <form onSubmit={handleSubmit} noValidate className="flex w-full max-w-sm flex-col gap-4">
            <h1 className="text-2xl font-semibold">Log in</h1>

            {submitError !== null && <ErrorAlert error={submitError} />}

            <div className="flex flex-col gap-2">
                <Label htmlFor="login-email">Email</Label>
                <Input
                    id="login-email"
                    type="email"
                    autoComplete="email"
                    value={email}
                    onChange={event => setEmail(event.target.value)}
                    aria-invalid={fieldErrors.email !== undefined}
                    aria-describedby={fieldErrors.email ? "login-email-error" : undefined}
                />
                {fieldErrors.email && (
                    <p id="login-email-error" className="text-sm text-destructive">{fieldErrors.email}</p>
                )}
            </div>

            <div className="flex flex-col gap-2">
                <Label htmlFor="login-password">Password</Label>
                <Input
                    id="login-password"
                    type="password"
                    autoComplete="current-password"
                    value={password}
                    onChange={event => setPassword(event.target.value)}
                    aria-invalid={fieldErrors.password !== undefined}
                    aria-describedby={fieldErrors.password ? "login-password-error" : undefined}
                />
                {fieldErrors.password && (
                    <p id="login-password-error" className="text-sm text-destructive">{fieldErrors.password}</p>
                )}
            </div>

            <Button type="submit" disabled={submitting}>
                {submitting && <Spinner aria-hidden />}
                {submitting ? "Logging in…" : "Log in"}
            </Button>

            <p className="text-sm text-muted-foreground">
                Don't have an account?
                {" "}
                <Link to={{ pathname: "/register", search: nextSearch(searchParams.get("next")) }} className="underline">
                    Create one
                </Link>
            </p>
        </form>
    );
}
