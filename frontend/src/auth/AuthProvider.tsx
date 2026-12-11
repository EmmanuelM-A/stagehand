import { useCallback, useEffect, useMemo, useState, type ReactNode } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { login as loginRequest, logout as logoutRequest, me, register as registerRequest } from "@/api/auth.ts";
import { refreshAccessToken, setAccessToken, setOnUnauthorized } from "@/api/client.ts";
import type { ViewableUser } from "@/api/types.ts";
import { AuthContext, type AuthContextValue, type AuthStatus } from "@/auth/AuthContext.ts";

interface AuthState {
    status: AuthStatus;
    user: ViewableUser | null;
    loggedOut: boolean;
}

const ANONYMOUS: AuthState = { status: "anonymous", user: null, loggedOut: false };

export default function AuthProvider({ children }: { children: ReactNode }) {
    const queryClient = useQueryClient();
    const [state, setState] = useState<AuthState>({ status: "loading", user: null, loggedOut: false });

    useEffect(() => {
        let cancelled = false;

        void (async () => {
            const user = await refreshAccessToken() ? await me().catch(() => null) : null;
            if (!cancelled) setState(user ? { status: "authenticated", user, loggedOut: false } : ANONYMOUS);
        })();

        return () => {
            cancelled = true;
        };
    }, []);

    useEffect(() => {
        setOnUnauthorized(() => {
            setAccessToken(null);
            queryClient.clear();
            setState(ANONYMOUS);
        });

        return () => setOnUnauthorized(null);
    }, [queryClient]);

    const login = useCallback(async (email: string, password: string) => {
        const user = await loginRequest(email, password);
        setState({ status: "authenticated", user, loggedOut: false });
        return user;
    }, []);

    const register = useCallback(async (email: string, password: string) => {
        await registerRequest(email, password);
        return login(email, password);
    }, [login]);

    const logout = useCallback(async () => {
        try {
            await logoutRequest();
        } finally {
            queryClient.clear();
            setState({ ...ANONYMOUS, loggedOut: true });
        }
    }, [queryClient]);

    const value = useMemo<AuthContextValue>(
        () => ({ ...state, login, register, logout }),
        [state, login, register, logout],
    );

    if (state.status === "loading") {
        return <div className="flex min-h-svh items-center justify-center text-muted-foreground">Loading…</div>;
    }

    return <AuthContext value={value}>{children}</AuthContext>;
}
