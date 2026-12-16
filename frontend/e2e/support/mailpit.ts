import { expect, type APIRequestContext } from "@playwright/test";

const MAILPIT_URL = "http://localhost:8025/api/v1";

/**
 * Waits for an email to `email` and returns the run link in it.
 */
export async function runLinkFromEmail(request: APIRequestContext, email: string): Promise<string> {
    let link: string | undefined;

    await expect.poll(async () => {
        const search = await request.get(`${MAILPIT_URL}/search`, { params: { query: `to:"${email}"` } });
        const { messages } = await search.json() as { messages: { ID: string }[] };

        for (const { ID } of messages) {
            const message = await (await request.get(`${MAILPIT_URL}/message/${ID}`)).json() as { Text: string };
            link = /https?:\/\/\S+\/runs\/[0-9a-f-]+/.exec(message.Text)?.[0];
            if (link) break;
        }

        return link;
    }, { timeout: 30_000 }).toBeTruthy();

    return link!;
}
