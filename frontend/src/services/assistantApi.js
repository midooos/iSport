import { getToken, readJsonResponse, requestApi } from "./api.js";

export async function askAssistant(message, context, previous, signal) {
  const response = await requestApi("/api/assistant/chat", {
    method: "POST",
    headers: { Authorization: `Bearer ${getToken()}`, "Content-Type": "application/json" },
    body: JSON.stringify({ message, context, previous }),
    signal,
  });
  return readJsonResponse(response, "Impossible de joindre l’assistant.");
}

export async function getAssistantData(resource, signal) {
  const response = await requestApi(`/api/assistant/${resource}`, {
    headers: { Authorization: `Bearer ${getToken()}` },
    signal,
  });
  return readJsonResponse(response, "Impossible de charger les données de l’assistant.");
}
