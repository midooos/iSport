import { useEffect, useState, useCallback, useRef } from "react";
import { call, live } from "./api";

export const days = ["Dim", "Lun", "Mar", "Mer", "Jeu", "Ven", "Sam"];
export function dateTime(s) {
  return new Date(s).toLocaleString("fr-FR", {
    day: "numeric",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
  });
}
export function usePanel(path) {
  const [data, set] = useState(),
    [busy, lock] = useState(false),
    [error, fail] = useState(""),
    [notice, show] = useState("");
  const gen = useRef(0);
  const reload = useCallback(async () => {
    const rev = ++gen.current;
    try {
      const d = await call(path);
      if (gen.current === rev) set(d);
    } catch (e) {
      if (gen.current === rev) fail(e.message);
    }
  }, [path]);
  useEffect(() => {
    const init = setTimeout(reload, 0);
    const remove = live(({ kind }) => {
      if (kind === "alert" || kind === "connected") reload();
    });
    return () => {
      clearTimeout(init);
      remove();
    };
  }, [reload]);
  useEffect(() => {
    if (!notice) return;
    const dismiss = setTimeout(() => show(""), 5500);
    return () => clearTimeout(dismiss);
  }, [notice]);
  async function act(task, message) {
    if (busy) return;
    lock(true);
    fail("");
    show("");
    try {
      const result = await task();
      await reload();
      show(typeof message === "function" ? message(result) : message);
      return true;
    } catch (e) {
      fail(e.message);
      return false;
    } finally {
      lock(false);
    }
  }
  return {
    data,
    busy,
    act,
    reload,
    status: (
      <>
        {error && (
          <p role="alert" className="pilot-error">
            {error}
          </p>
        )}
        {notice && (
          <p className="pilot-ok" role="status">
            {notice}
          </p>
        )}
        {!data && !error && <p role="status">Chargement…</p>}
      </>
    ),
  };
}
