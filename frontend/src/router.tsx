import { createBrowserRouter } from "react-router";
import RedirectIfAuthenticated from "@/auth/RedirectIfAuthenticated.tsx";
import RequireAuth from "@/auth/RequireAuth.tsx";
import AppLayout from "@/components/layout/AppLayout.tsx";
import LoginPage from "@/pages/LoginPage.tsx";
import RegisterPage from "@/pages/RegisterPage.tsx";

export const router = createBrowserRouter([
    {
        element: <RedirectIfAuthenticated />,
        children: [
            { path: "/login", element: <LoginPage /> },
            { path: "/register", element: <RegisterPage /> },
        ],
    },
    {
        element: <RequireAuth />,
        children: [
            {
                element: <AppLayout />,
                children: [
                    { path: "/", element: <p>Workflows page</p> },
                ],
            },
        ],
    },
]);
