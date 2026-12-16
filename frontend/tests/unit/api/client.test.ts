import { describe, expect, it } from "vitest";
import { api, setAccessToken } from "@/api/client.ts";
import { fail, noContent, ok, stubFetch } from "../../support/api.ts";

describe("api client", () => {
    it("refreshes once when two requests get a 401 with an expired token", async () => {
        setAccessToken("expired");
        const fetchMock = stubFetch({
            "POST auth/refresh-token": async () => {
                await new Promise(resolve => setTimeout(resolve, 10));
                return ok({ accessToken: "fresh" });
            },
            "GET workflows": init => new Headers(init.headers).get("Authorization") === "Bearer fresh"
                ? ok([])
                : fail(401),
        });

        await Promise.all([api.get("workflows"), api.get("workflows")]);

        expect(fetchMock.requests().filter(request => request === "POST auth/refresh-token")).toHaveLength(1);
    });

    it("resolves with nothing when a DELETE returns 204 with no body", async () => {
        setAccessToken("token-1");
        stubFetch({ "DELETE workflows/workflow-1": () => noContent() });

        await expect(api.delete("workflows/workflow-1")).resolves.toBeUndefined();
    });
});
