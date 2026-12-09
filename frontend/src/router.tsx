import { createBrowserRouter } from "react-router";
import App from "@/App.tsx";
import RootLayout from "@/layouts/RootLayout.tsx";

export const router = createBrowserRouter([
    {
        path: "/",
        element: <RootLayout />,
        children: [
            { index: true, element: <App /> },
            { path: "login", element: <p>Login page</p> },
        ],
    },
]);
