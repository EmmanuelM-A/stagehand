import { Navigate, Outlet, useLocation } from "react-router";
import { nextSearch } from "@/auth/nextSearch.ts";
import { useAuth } from "@/auth/useAuth.ts";

export default function RequireAuth() {
    const { status, loggedOut } = useAuth();
    const location = useLocation();

    if (status === "loading") {
        return <div className="flex min-h-svh items-center justify-center text-muted-foreground">Loading…</div>;
    }

    if (status === "anonymous") {
        const search = loggedOut ? "" : nextSearch(location.pathname + location.search);
        return <Navigate to={`/login${search}`} replace />;
    }

    return <Outlet />;
}
