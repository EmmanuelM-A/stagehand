import { Navigate, Outlet } from "react-router";
import { useAuth } from "@/auth/useAuth.ts";

export default function RedirectIfAuthenticated() {
    const { status } = useAuth();

    if (status === "authenticated") {
        return <Navigate to="/workflows" replace />;
    }

    return <Outlet />;
}
