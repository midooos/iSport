import { getToken, readJsonResponse, requestApi } from "../services/api";
export async function call(path, body, method = body ? "POST" : "GET") {
  const r = await requestApi("/api/" + path, {
    method,
    headers: {
      Authorization: "Bearer " + getToken(),
      "Content-Type": "application/json",
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  if (r.status === 204) return;
  return readJsonResponse(r, "Action impossible pour le moment.");
}
export function live(handler) {
  const onMessage = (e) => handler(e.detail);
  window.addEventListener("pilot:live", onMessage);
  return () => window.removeEventListener("pilot:live", onMessage);
}
