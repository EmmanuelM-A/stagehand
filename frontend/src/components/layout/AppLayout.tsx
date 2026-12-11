import { useState } from "react";
import { Link, NavLink, Outlet, useNavigate } from "react-router";
import { useAuth } from "@/auth/useAuth.ts";
import { Button } from "@/components/ui/button.tsx";
import { cn } from "cn";

const NAV_LINKS = [
    { to: "/workflows", label: "Workflows" },
    { to: "/files", label: "Files" },
];

export default function AppLayout() {
    const { user, logout } = useAuth();
    const navigate = useNavigate();
    const [loggingOut, setLoggingOut] = useState(false);

    async function handleLogout() {
        setLoggingOut(true);

        try {
            await logout();
        } finally {
            void navigate("/login", { replace: true });
        }
    }

    return (
        <div className="flex min-h-svh flex-col">
            <header className="border-b">
                <div className="mx-auto flex h-14 w-full max-w-6xl items-center gap-6 px-4">
                    <Link to="/workflows" className="font-semibold">Stagehand</Link>

                    <nav className="flex items-center gap-4 text-sm">
                        {NAV_LINKS.map(link => (
                            <NavLink
                                key={link.to}
                                to={link.to}
                                className={({ isActive }) => cn(
                                    "transition-colors hover:text-foreground",
                                    isActive ? "font-medium text-foreground" : "text-muted-foreground",
                                )}
                            >
                                {link.label}
                            </NavLink>
                        ))}
                    </nav>

                    <div className="ml-auto flex items-center gap-3 text-sm">
                        <span className="text-muted-foreground">{user?.email}</span>
                        <Button variant="outline" size="sm" onClick={handleLogout} disabled={loggingOut}>
                            {loggingOut ? "Logging out…" : "Log out"}
                        </Button>
                    </div>
                </div>
            </header>

            <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-6">
                <Outlet />
            </main>
        </div>
    );
}
