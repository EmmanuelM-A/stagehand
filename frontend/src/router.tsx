import { createBrowserRouter, Navigate, type RouteObject } from "react-router";
import RedirectIfAuthenticated from "@/auth/RedirectIfAuthenticated.tsx";
import RequireAuth from "@/auth/RequireAuth.tsx";
import AppLayout from "@/components/layout/AppLayout.tsx";
import FilesPage from "@/pages/FilesPage.tsx";
import LoginPage from "@/pages/LoginPage.tsx";
import NotFoundPage from "@/pages/NotFoundPage.tsx";
import RegisterPage from "@/pages/RegisterPage.tsx";
import RunPage from "@/pages/RunPage.tsx";
import WorkflowBuilderPage from "@/pages/WorkflowBuilderPage.tsx";
import WorkflowRunsPage from "@/pages/WorkflowRunsPage.tsx";
import WorkflowsPage from "@/pages/WorkflowsPage.tsx";

export const routes: RouteObject[] = [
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
                    { path: "/", element: <Navigate to="/workflows" replace /> },
                    { path: "/workflows", element: <WorkflowsPage /> },
                    { path: "/workflows/new", element: <WorkflowBuilderPage /> },
                    { path: "/workflows/:id", element: <p>Workflow builder (edit)</p> },
                    { path: "/workflows/:id/runs", element: <WorkflowRunsPage /> },
                    { path: "/runs/:id", element: <RunPage /> },
                    { path: "/files", element: <FilesPage /> },
                ],
            },
        ],
    },
    { path: "*", element: <NotFoundPage /> },
];

export const router = createBrowserRouter(routes);
