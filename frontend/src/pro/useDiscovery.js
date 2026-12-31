import { useEffect, useState, useRef } from "react";
import { call } from "./api";
import { emptyFilters, filterGames, savedFilters } from "./discover";

export function useDiscovery(user, events, search) {
  const uid = user?.id;
  const [filters, set] = useState(() => {
    const scope = new URLSearchParams(search).get("vue");
    return ["favoris", "agenda", "profil"].includes(scope)
      ? { ...emptyFilters, scope }
      : emptyFilters;
  });
  const [memory, remember] = useState(() => savedFilters(uid));
  const [account, update] = useState({});
  const [error, warn] = useState("");
  const [busy, lock] = useState(false);
  const revision = useRef(0);
  const prefs = account.uid === uid ? account.prefs : null;
  const saved = account.uid === uid ? account.saved : null;
  useEffect(() => {
    if (!uid) return;
    let active = true;
    function refresh() {
      const request = ++revision.current;
      Promise.allSettled([call("saved"), call("settings")]).then(
        ([ids, settings]) => {
          if (active && revision.current === request) {
            update({ uid, saved: ids.value, prefs: settings.value });
            warn(
              ids.status === "rejected"
                ? "Impossible de charger tes favoris. Réessaie en actualisant la page."
                : "",
            );
          }
        },
      );
    }
    refresh();
    window.addEventListener("focus", refresh);
    return () => {
      active = false;
      window.removeEventListener("focus", refresh);
    };
  }, [uid]);
  const filteredEvents = filterGames(events, filters, {
    uid,
    prefs,
    saved: saved || [],
  });
  const isFiltering =
    filters.scope !== "tous" ||
    !!(
      filters.day ||
      filters.open ||
      filters.after ||
      filters.q ||
      filters.sports.length
    );
  function resetFilters() {
    set(emptyFilters);
  }
  function save(current) {
    try {
      if (current)
        localStorage.setItem(
          "isport.discovery." + uid,
          JSON.stringify(current),
        );
      else localStorage.removeItem("isport.discovery." + uid);
      remember(current);
      warn("");
    } catch {
      warn("Ce navigateur ne permet pas de mémoriser la recherche.");
    }
  }
  async function toggle(id) {
    if (busy || !saved) return;
    lock(true);
    warn("");
    try {
      const ids = await call(
        "saved/" + id,
        { saved: !saved.includes(id) },
        "PUT",
      );
      revision.current++;
      update((a) => ({ ...a, uid, saved: ids }));
    } catch (e) {
      warn(e.message);
    } finally {
      lock(false);
    }
  }
  return {
    filters,
    set,
    resetFilters,
    filteredEvents,
    isFiltering,
    memory,
    save,
    prefs,
    saved,
    busy,
    toggle,
    error,
  };
}
