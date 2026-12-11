import { createContext } from "react";
import type { ViewableUser } from "@/api/types.ts";

export type AuthStatus = "loading" | "authenticated" | "anonymous";

export interface AuthContextValue {
    status: AuthStatus;
    user: ViewableUser | null;
    loggedOut: boolean;
    login: (email: string, password: string) => Promise<ViewableUser>;
    register: (email: string, password: string) => Promise<ViewableUser>;
    logout: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextValue | null>(null);
