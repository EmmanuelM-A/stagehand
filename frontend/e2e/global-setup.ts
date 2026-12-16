const BASE_URL = "http://localhost:5173";
const MAILPIT_URL = "http://localhost:8025";

async function status(url: string): Promise<number | null> {
    try {
        return (await fetch(url)).status;
    } catch {
        return null;
    }
}

export default async function globalSetup() {
    if (await status(`${BASE_URL}/api/v1/auth/me`) !== 401) {
        throw new Error(
            "The gateway isn't answering through the Vite proxy. Start the infrastructure (docker compose up -d), "
            + "the gateway and the worker before running the e2e tests.",
        );
    }

    if (await status(`${MAILPIT_URL}/api/v1/info`) !== 200) {
        throw new Error("Mailpit isn't running on port 8025. Start it with docker compose up -d mailpit.");
    }
}
