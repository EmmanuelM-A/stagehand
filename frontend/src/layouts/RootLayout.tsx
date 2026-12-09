import { useEffect, useState } from "react";
import { Outlet } from "react-router";
import { refreshAccessToken } from "@/api/client.ts";
import { useUnauthorizedRedirect } from "@/hooks/useUnauthorizedRedirect.ts";

export default function RootLayout() {
    const [sessionChecked, setSessionChecked] = useState(false);

    useUnauthorizedRedirect();

    useEffect(() => {
        void refreshAccessToken().finally(() => setSessionChecked(true));
    }, []);

    if (!sessionChecked) return null;

    return <Outlet />;
}
