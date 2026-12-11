import { render } from "@testing-library/react";
import { QueryClientProvider } from "@tanstack/react-query";
import { createMemoryRouter, RouterProvider } from "react-router";
import AuthProvider from "@/auth/AuthProvider.tsx";
import { queryClient } from "@/lib/queryClient.ts";
import { routes } from "@/router.tsx";

export function renderApp(...history: string[]) {
    const router = createMemoryRouter(routes, { initialEntries: history });

    render(
        <QueryClientProvider client={queryClient}>
            <AuthProvider>
                <RouterProvider router={router} />
            </AuthProvider>
        </QueryClientProvider>,
    );

    return router;
}
