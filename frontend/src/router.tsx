import { createBrowserRouter } from "react-router";
import App from "@/App.tsx";
import RegisterForm from "@/auth/RegisterForm.tsx";
import RequireAuth from "@/auth/RequireAuth.tsx";

export const router = createBrowserRouter([
    { path: "/login", element: <p>Login page</p> },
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
            { path: "/", element: <App /> },
        ],
    },
]);
