import { Link } from "react-router";
import { buttonVariants } from "@/components/ui/button.tsx";

export default function NotFoundPage() {
    return (
        <main className="flex min-h-svh flex-col items-center justify-center gap-4 p-4 text-center">
            <p className="text-sm font-medium text-muted-foreground">404</p>
            <h1 className="text-2xl font-semibold">Page not found</h1>
            <p className="text-sm text-muted-foreground">The page you're looking for doesn't exist or has moved.</p>
            <Link to="/" className={buttonVariants()}>Go home</Link>
        </main>
    );
}
