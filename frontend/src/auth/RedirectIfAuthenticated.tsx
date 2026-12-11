import { Navigate, Outlet, useSearchParams } from "react-router";
import { safeNextPath } from "@/auth/safeNextPath.ts";
import { useAuth } from "@/auth/useAuth.ts";

export default function RedirectIfAuthenticated() {
    const { status } = useAuth();
    const [searchParams] = useSearchParams();

    if (status === "authenticated") {
        return <Navigate to={safeNextPath(searchParams.get("next"), "/workflows")} replace />;
    }

    return <Outlet />;
}
