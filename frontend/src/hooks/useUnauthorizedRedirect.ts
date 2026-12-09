import { useEffect } from "react";
import { useNavigate } from "react-router";
import { useQueryClient } from "@tanstack/react-query";
import { setAccessToken, setOnUnauthorized } from "@/api/client.ts";

/**
 * Sends the user to the login page when their session can't be refreshed. Call once, in the root layout.
 */
export function useUnauthorizedRedirect(): void {
    const navigate = useNavigate();
    const queryClient = useQueryClient();

    useEffect(() => {
        setOnUnauthorized(() => {
            setAccessToken(null);
            queryClient.clear();
            void navigate("/login", { replace: true });
        });

        return () => setOnUnauthorized(null);
    }, [navigate, queryClient]);
}
