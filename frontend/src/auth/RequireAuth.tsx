import { Navigate, Outlet, useLocation } from "react-router";
import { nextSearch } from "@/auth/nextSearch.ts";
import { useAuth } from "@/auth/useAuth.ts";

export default function RequireAuth() {
    const { status } = useAuth();
    const location = useLocation();

    if (status === "loading") {
        return <div className="flex min-h-svh items-center justify-center text-muted-foreground">Loading…</div>;
    }

    if (status === "anonymous") {
        return <Navigate to={`/login${nextSearch(location.pathname + location.search)}`} replace />;
    }

    return <Outlet />;
}
