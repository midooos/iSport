import { getToken, readJsonResponse, requestApi } from "./api.js";
import { fetchUnreadMessageCounts } from "./eventApi.js";

const base = "/api/notifications";

async function request(suffix, method = "GET", community = false) {
  const token = getToken();
  if (!token) throw Object.assign(new Error("Reconnecte-toi."), { status: 401 });
  const response = await requestApi(base + suffix + (community ? "?community=true" : ""), {
    method, headers: { Authorization: "Bearer " + token },
  });
  if (response.status === 204 && suffix === "/read-all") return;
  return readJsonResponse(response, "Impossible de charger les alertes.");
}

export async function fetchNotifications(expanded, community = false) {
  // La liste peut être longue. La cloche fermée demande uniquement les compteurs.
  const [rows, data] = await Promise.all([
    fetchUnreadMessageCounts(),
    request(expanded ? "" : "/unread-count", "GET", community),
  ]);
  if (expanded && (!Array.isArray(data) || data.some(item =>
    !Number.isSafeInteger(item?.id) || item.id <= 0 || typeof item.read !== "boolean" ||
    typeof item.createdAt !== "string" || !Number.isFinite(Date.parse(item.createdAt)) ||
    typeof item.message !== "string" || !["UPDATED", "CANCELLED","BOOKING","INFO","REPORT","MATCH","SOCIAL"].includes(item.type)
  ))) throw new Error("Liste des alertes invalide.");
  const unread = expanded ? data.filter(item => !item.read).length : data?.unread;
  if (!Number.isSafeInteger(unread) || unread < 0) throw new Error("Compteur invalide.");
  const chats = rows.filter(item => item.unreadCount > 0);
  return {
    chats, alerts: expanded ? data : null, unread,
    total: chats.reduce((sum, chat) => sum + chat.unreadCount, unread),
    counts: Object.fromEntries(chats.map(chat => [chat.eventId, chat.unreadCount])),
  };
}

export function markAlertRead(id) {
  if (!Number.isSafeInteger(id) || id <= 0) throw new Error("Identifiant invalide.");
  return request("/" + id + "/read", "POST");
}

export function markAllAlertsRead(community = false) {
  return request("/read-all", "POST", community);
}
