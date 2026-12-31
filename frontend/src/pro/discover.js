export const emptyFilters = {
  scope: "tous",
  sports: [],
  q: "",
  day: "",
  after: "",
  open: false,
};

const aliases = {
  Football: "foot soccer",
  Basketball: "basket basket-ball",
  Running: "course jogging footing",
  "Volley-ball": "volley volleyball",
};
export function fold(value) {
  return String(value ?? "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .trim();
}
export function dateKey(date) {
  return [
    date.getFullYear(),
    String(date.getMonth() + 1).padStart(2, "0"),
    String(date.getDate()).padStart(2, "0"),
  ].join("-");
}
export function isPersonal(event, prefs) {
  if (!prefs) return false;
  const day = new Date(event.startsAt).getDay();
  return (
    (!prefs.sport || fold(event.sport) === fold(prefs.sport)) &&
    (!prefs.city || fold(event.place).includes(fold(prefs.city))) &&
    (!prefs.days?.length || prefs.days.includes(day)) &&
    (!prefs.hour || event.startsAt.slice(11, 16) >= prefs.hour.slice(0, 5))
  );
}
export function filterGames(
  events,
  filters,
  { uid, saved = [], prefs, now = new Date() } = {},
) {
  const f = { ...emptyFilters, ...filters };
  const terms = fold(f.q).split(/\s+/).filter(Boolean);
  const relative = (n) =>
    dateKey(new Date(now.getFullYear(), now.getMonth(), now.getDate() + n));
  const today = relative(0),
    tomorrow = relative(1),
    weekEnd = relative((7 - now.getDay()) % 7);
  return events.filter((e) => {
    if (f.scope === "favoris" && !saved.includes(e.id)) return false;
    if (f.scope === "agenda" && !e.joinedByMe && e.organizerId !== uid)
      return false;
    if (f.scope === "profil" && !isPersonal(e, prefs)) return false;
    if (f.open && e.joined >= e.max) return false;
    if (f.sports.length && !f.sports.includes(e.sport)) return false;
    const day = e.startsAt.slice(0, 10);
    if (f.day === "weekend") {
      if (
        day < today ||
        day > weekEnd ||
        ![0, 6].includes(new Date(e.startsAt).getDay())
      )
        return false;
    } else if (f.day && day !== ({ today, tomorrow }[f.day] || f.day))
      return false;
    if (f.after && e.startsAt.slice(11, 16) < f.after) return false;
    const content = fold(
      [e.sport, aliases[e.sport], e.title, e.place, e.organizerLogin].join(" "),
    );
    return terms.every((word) => content.includes(word));
  });
}
export function savedFilters(uid) {
  try {
    const f = JSON.parse(localStorage.getItem("isport.discovery." + uid));
    if (!f || !Array.isArray(f.sports) || typeof f.q !== "string") return null;
    if (f.day?.includes("-") && f.day < dateKey(new Date())) return null;
    return { ...emptyFilters, ...f };
  } catch {
    return null;
  }
}
