import { getToken, readJsonResponse, requestApi } from "./api.js";

export async function getAssistantData(resource, signal) {
  const response = await requestApi(`/api/assistant/${resource}`, {
    headers: { Authorization: `Bearer ${getToken()}` },
    signal,
  });
  return readJsonResponse(response, "Impossible de charger les données de l’assistant.");
}
