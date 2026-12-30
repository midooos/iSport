import { useCallback, useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "./useAuth.js";
import { NotificationContext } from "./useNotifications.js";
import { fetchNotifications } from "../services/notifications.js";
import { getToken } from "../services/api.js";

export default function NotificationProvider({ children }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [data, setData] = useState({
    chats: [],
    alerts: null,
    total: 0,
    counts: {},
  });
  const [error, setError] = useState("");
  const [connected, setConnected] = useState(false);
  const [open, setOpen] = useState(false);
  const [revision, setRevision] = useState(0);
  const refresh = useCallback(() => setRevision((n) => n + 1), []);

  useEffect(() => {
    const token = getToken();
    if (!user?.id || !token) return;
    let disposed = false;
    let cursor = "";
    let timer;
    let controller;
    let backoff = 1000;
    async function listen() {
      if (disposed || document.hidden || token !== getToken() || controller) return;
      const request = new AbortController();
      controller = request;
      let delay = 60;
      try {
        const response = await fetch("/api/live?since=" + encodeURIComponent(cursor), {
          headers: { Authorization: "Bearer " + token },
          cache: "no-store", signal: request.signal,
        });
        if (disposed || token !== getToken()) return;
        if (response.status === 401) { logout(); return; }
        if (!response.ok) throw new Error("Flux indisponible");
        const data = await response.json();
        if (disposed || token !== getToken() || request.signal.aborted) return;
        if (!data.cursor || data.kind === "retry") throw new Error("Nouvelle tentative");
        cursor = data.cursor;
        setConnected(true);
        backoff = 1000;
        if (data.kind === "sync") {
          window.dispatchEvent(new CustomEvent("pilot:live", { detail: { kind: "connected" } }));
          refresh();
        }
      } catch {
        if (disposed || request.signal.aborted) return;
        setConnected(false);
        delay = backoff;
        backoff = Math.min(backoff * 2, 30000);
      } finally {
        controller = null;
        if (!disposed && !document.hidden) timer = setTimeout(listen, delay);
      }
    }
    function visibility() {
      clearTimeout(timer);
      if (document.hidden) controller?.abort();
      else listen();
    }
    document.addEventListener("visibilitychange", visibility);
    listen();
    return () => {
      disposed = true;
      clearTimeout(timer);
      controller?.abort();
      document.removeEventListener("visibilitychange", visibility);
    };
  }, [user?.id, logout, refresh]);
  useEffect(() => {
    if (!user) return;
    const token = getToken();
    let disposed = false;
    let busy = false;
    async function load() {
      if (busy || document.hidden || getToken() !== token) return;
      busy = true;
      try {
        const next = await fetchNotifications(open, true);
        if (disposed || token !== getToken()) return;
        setData(next);
        setError("");
      } catch (e) {
        if (disposed || token !== getToken()) return;
        if (e.status === 401) {
          logout();
          navigate("/login", {
            replace: true,
            state: { message: "Ta session a expiré. Reconnecte-toi." },
          });
        } else {
          setError(e.message);
        }
      } finally {
        busy = false;
      }
    }
    load();
    const timer = window.setInterval(load, 60000);
    const prefs = (e) => {
      if (e.detail.kind === "prefs") load();
    };
    window.addEventListener("pilot:live", prefs);
    document.addEventListener("visibilitychange", load);
    return () => {
      disposed = true;
      window.removeEventListener("pilot:live", prefs);
      window.clearInterval(timer);
      document.removeEventListener("visibilitychange", load);
    };
  }, [user, logout, navigate, revision, open]);

  return (
    <NotificationContext.Provider
      value={{ ...data, connected, open, setOpen, error, refresh }}
    >
      {children}
    </NotificationContext.Provider>
  );
}
