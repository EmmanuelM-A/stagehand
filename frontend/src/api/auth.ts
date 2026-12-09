import type { ViewableUser } from "@/api/types.ts";
import { api, refreshAccessToken, setAccessToken } from "@/api/client.ts";

export async function register(email: string, password: string): Promise<ViewableUser> {
    return api.post<ViewableUser>("auth/register", { email, password });
}

export async function login(email: string, password: string): Promise<ViewableUser> {
    const { user, accessToken } = await api
        .post<{ user: ViewableUser; accessToken: string }>("auth/login", { email, password });

    setAccessToken(accessToken);

    return user;
}

export async function logout(): Promise<void> {
    try {
        await refreshAccessToken(); // Ensure the access token is valid before logging out
        await api.post<null>("auth/logout");
    } finally {
        setAccessToken(null);
    }
}

export async function me(): Promise<ViewableUser> {
    return api.get<ViewableUser>("auth/me");
}
