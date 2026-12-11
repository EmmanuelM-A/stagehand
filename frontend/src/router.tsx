import { createBrowserRouter } from "react-router";
import RedirectIfAuthenticated from "@/auth/RedirectIfAuthenticated.tsx";
import RegisterForm from "@/auth/RegisterForm.tsx";
import RequireAuth from "@/auth/RequireAuth.tsx";
import AppLayout from "@/components/layout/AppLayout.tsx";
import LoginPage from "@/pages/LoginPage.tsx";

export const router = createBrowserRouter([
    {
        element: <RedirectIfAuthenticated />,
        children: [
            { path: "/login", element: <LoginPage /> },
        ],
    },
    {
        path: "/register",
        element: (
            <main className="flex min-h-svh items-center justify-center p-4">
                <RegisterForm />
            </main>
        ),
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
