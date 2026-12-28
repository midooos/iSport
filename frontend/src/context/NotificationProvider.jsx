import { useCallback, useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "./useAuth.js";
import { NotificationContext } from "./useNotifications.js";
import { fetchNotifications } from "../services/notifications.js";
import { getToken } from "../services/api.js";

export default function NotificationProvider({ children }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [data, setData] = useState({ chats: [], alerts: null, total: 0, counts: {} });
  const [error, setError] = useState("");
  const [open, setOpen] = useState(false);
  const [revision, setRevision] = useState(0);
  const refresh = useCallback(() => setRevision(n => n + 1), []);

  useEffect(() => {
    if (!user) return;
    const token = getToken();
    let disposed = false;
    let busy = false;
    async function load() {
      if (busy || document.hidden || getToken() !== token) return;
      busy = true;
      try {
        const next = await fetchNotifications(open);
        if (disposed || token !== getToken()) return;
        setData(next);
        setError("");
      } catch (e) {
        if (disposed || token !== getToken()) return;
        if (e.status === 401) {
          logout();
          navigate("/login", { replace: true, state: { message: "Ta session a expiré. Reconnecte-toi." } });
        } else {
          setError(e.message);
        }
      } finally {
        busy = false;
      }
    }
    load();
    const timer = window.setInterval(load, 30000);
    document.addEventListener("visibilitychange", load);
    return () => {
      disposed = true;
      window.clearInterval(timer);
      document.removeEventListener("visibilitychange", load);
    };
  }, [user, logout, navigate, revision, open]);

  return (
    <NotificationContext.Provider value={{ ...data, open, setOpen, error, refresh }}>
      {children}
    </NotificationContext.Provider>
  );
}
