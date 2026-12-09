import { Navigate, Outlet, useLocation } from "react-router";
import { useAuth } from "@/auth/useAuth.ts";

export default function RequireAuth() {
    const { status } = useAuth();
    const location = useLocation();

    if (status === "loading") {
        return <div className="flex min-h-svh items-center justify-center text-muted-foreground">Loading…</div>;
    }

    if (status === "anonymous") {
        const next = encodeURIComponent(location.pathname + location.search);
        return <Navigate to={`/login?next=${next}`} replace />;
    }

    return <Outlet />;
}
