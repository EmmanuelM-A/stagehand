import type { ViewableUser } from "@/api/types.ts";
import { api, setAccessToken } from "@/api/client.ts";

export async function register(email: string, password: string): Promise<ViewableUser> {
    const { registeredUser } = await api
        .post<{ registeredUser: ViewableUser }>("auth/register", { email, password });

    return registeredUser;
}

export async function login(email: string, password: string): Promise<ViewableUser> {
    const { user, accessToken } = await api
        .post<{ user: ViewableUser; accessToken: string }>("auth/login", { email, password });

    setAccessToken(accessToken);

    return user;
}

export async function logout(): Promise<void> {
    try {
        await api.post<null>("auth/logout");
    } finally {
        setAccessToken(null);
    }
}

export async function me(): Promise<ViewableUser> {
    const { currentUser } = await api.get<{ currentUser: ViewableUser }>("auth/me");
    return currentUser;
}
