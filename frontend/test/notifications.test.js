import test from "node:test";
import assert from "node:assert/strict";
import { fetchNotifications, markAlertRead, markAllAlertsRead } from "../src/services/notifications.js";

function setup(t, responder) {
  const previous = Object.getOwnPropertyDescriptor(globalThis, "localStorage");
  Object.defineProperty(globalThis, "localStorage", {
    configurable: true, value: { getItem: () => "session-test" },
  });
  t.after(() => {
    if (previous) Object.defineProperty(globalThis, "localStorage", previous);
    else delete globalThis.localStorage;
  });
  t.mock.method(globalThis, "fetch", async (path, options) => {
    assert.equal(options.headers.Authorization, "Bearer session-test");
    return responder(path, options.method ?? "GET");
  });
}

test("la cloche additionne alertes et messages sans ouvrir la discussion", async t => {
  setup(t, (path, method) => {
    assert.equal(method, "GET");
    if (path === "/api/notifications/unread-count") return Response.json({ unread: 2 });
    assert.equal(path, "/api/events/messages/unread");
    return Response.json([{ eventId: 4, eventTitle: "Padel", unreadCount: 3 }]);
  });
  const data = await fetchNotifications(false);
  assert.equal(data.total, 5);
  assert.deepEqual(data.counts, { 4: 3 });
  assert.equal(data.alerts, null);
});

test("lire une ou toutes les alertes conserve les messages non lus", async t => {
  const alerts = [
    { id: 7, type: "CANCELLED", message: "Match annulé", read: false, createdAt: "2026-12-27T15:00:00" },
    { id: 6, type: "UPDATED", message: "Nouvelle heure", read: false, createdAt: "2026-12-26T15:00:00" },
  ];
  setup(t, (path, method) => {
    if (path === "/api/events/messages/unread") return Response.json([{ eventId: 3, unreadCount: 1 }]);
    if (path === "/api/notifications") return Response.json(alerts);
    assert.equal(method, "POST");
    if (path === "/api/notifications/7/read") {
      alerts[0].read = true;
      return Response.json(alerts[0]);
    }
    assert.equal(path, "/api/notifications/read-all");
    for (const item of alerts) item.read = true;
    return new Response(null, { status: 204 });
  });
  assert.equal((await fetchNotifications(true)).total, 3);
  await markAlertRead(7);
  assert.equal((await fetchNotifications(true)).total, 2);
  await markAllAlertsRead();
  const snapshot = await fetchNotifications(true);
  assert.equal(snapshot.total, 1);
  assert.equal(snapshot.alerts.length, 2);
});

test("une erreur de session ne devient pas une boîte vide", async t => {
  setup(t, () => Response.json({ message: "Session expirée" }, { status: 401 }));
  await assert.rejects(fetchNotifications(true), { status: 401 });
  await assert.rejects(markAllAlertsRead(), { status: 401 });
});

test("un compteur invalide est refusé", async t => {
  setup(t, path => Response.json(path.endsWith("/unread-count") ? { unread: -1 } : []));
  await assert.rejects(fetchNotifications(false), /invalide/);
});

test("une date invalide est signalée avant l’affichage", async t => {
  const item = { id: 6, type: "UPDATED", message: "Autre lieu", read: false, createdAt: "?" };
  setup(t, path => Response.json(path === "/api/notifications" ? [item] : []));
  await assert.rejects(fetchNotifications(true), /invalide/);
});
