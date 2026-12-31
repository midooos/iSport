import { NextMatch } from "./PlayerCard";
import { Link } from "react-router-dom";
import { useEffect, useState } from "react";
import { SPORTS } from "../utils/sports";
import { dateKey, filterGames } from "./discover";
import { call } from "./api";
import { fetchUpcomingEvents } from "../services/eventApi";
import "./discover.css";

const covers = {
  Football: "football",
  Basketball: "basket",
  Padel: "padel",
  Tennis: "tennis",
};
const scopes = {
  tous: "Explorer",
  profil: "Pour moi",
  agenda: "Mon agenda",
  favoris: "Favoris",
};
const quick = {
  today: "Aujourd’hui",
  tomorrow: "Demain",
  weekend: "Ce week-end",
};
export function Discover({ model, ready }) {
  const {
    filters: f,
    set,
    resetFilters,
    filteredEvents,
    isFiltering,
    memory,
    save,
    prefs,
    saved,
    error,
  } = model;
  const patch = (values) => set({ ...f, ...values });
  const count = filteredEvents.length;
  const [today] = useState(() => dateKey(new Date()));
  const exact = f.day.includes("-");
  const [show, toggle] = useState(false);
  return (
    <section className="match-discovery" aria-label="Trouver une rencontre">
      <div className="match-views">
        {Object.entries(scopes).map(([value, label]) => (
          <button
            key={value}
            aria-pressed={value === f.scope}
            type="button"
            onClick={() => patch({ scope: value })}
          >
            {label}
            {value === "favoris" && saved?.length > 0
              ? " (" + saved.length + ")"
              : ""}
          </button>
        ))}
      </div>
      {f.scope === "profil" && (
        <p className="match-hint">
          {prefs
            ? [
                prefs.sport || "Tous les sports",
                prefs.city || "Toutes les villes",
                prefs.days.length
                  ? prefs.days
                      .map(
                        (n) =>
                          [
                            "dim.",
                            "lun.",
                            "mar.",
                            "mer.",
                            "jeu.",
                            "ven.",
                            "sam.",
                          ][n],
                      )
                      .join(" ")
                  : "Tous les jours",
                "dès " + prefs.hour.slice(0, 5),
              ].join(" · ")
            : "Vérifie tes disponibilités."}{" "}
          <Link to="/profile#sport">Modifier mes préférences</Link>
        </p>
      )}
      {f.scope === "favoris" && (
        <p className="match-hint">
          Enregistre une rencontre avec le marque-page. Tu la retrouveras sur
          tes appareils, sans réserver de place.
        </p>
      )}
      {f.scope === "agenda" && (
        <p className="match-hint">
          Les rencontres que tu organises et celles auxquelles tu es inscrit.
        </p>
      )}
      <div className="match-box" role="search">
        <div className="match-line">
          <label className="match-search">
            <svg
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2"
              aria-hidden="true"
            >
              <circle cx="10" cy="10" r="7" />
              <path d="m15 15 6 6" />
            </svg>
            <input
              type="search"
              aria-label="Sport, lieu, rencontre ou organisateur"
              placeholder="Ex. foot Ariana, padel…"
              value={f.q}
              onChange={(e) => patch({ q: e.target.value })}
              maxLength={120}
            />
          </label>
          <button
            type="button"
            className="match-dates"
            aria-expanded={show}
            onClick={() => toggle(!show)}
          >
            {exact || f.after
              ? [
                  exact ? f.day.split("-").reverse().join("/") : "",
                  f.after && "Dès " + f.after,
                ]
                  .filter(Boolean)
                  .join(" · ")
              : "Date et heure"}{" "}
            <span aria-hidden="true">{show ? "−" : "+"}</span>
          </button>
        </div>
        {show && (
          <div className="match-when">
            <label>
              Date précise
              <input
                type="date"
                min={today}
                value={exact ? f.day : ""}
                onChange={(e) => patch({ day: e.target.value })}
              />
            </label>
            <label>
              À partir de
              <input
                type="time"
                value={f.after}
                onChange={(e) => patch({ after: e.target.value })}
              />
            </label>
            <button
              type="button"
              className="match-text"
              onClick={() => patch({ after: "", day: "" })}
            >
              Effacer la date et l’heure
            </button>
          </div>
        )}
        <div
          className="match-chips"
          aria-label="Sports, plusieurs choix possibles"
        >
          {SPORTS.map((sport) => (
            <button
              key={sport}
              type="button"
              aria-pressed={f.sports.includes(sport)}
              onClick={() =>
                patch({
                  sports: f.sports.includes(sport)
                    ? f.sports.filter((v) => v !== sport)
                    : [...f.sports, sport],
                })
              }
            >
              {covers[sport] && (
                <img src={"/home/" + covers[sport] + ".webp"} alt="" />
              )}
              {sport}
            </button>
          ))}
        </div>
        <div className="match-chips match-period">
          {Object.entries(quick).map(([value, label]) => (
            <button
              type="button"
              key={value}
              aria-pressed={value === f.day}
              onClick={() => patch({ day: f.day === value ? "" : value })}
            >
              {label}
            </button>
          ))}
          <button
            type="button"
            aria-pressed={f.open}
            onClick={() => patch({ open: !f.open })}
          >
            Places libres
          </button>
        </div>
      </div>
      <div className="match-result">
        <h2 aria-live="polite">
          {ready
            ? count + (count === 1 ? " rencontre" : " rencontres")
            : "Prochaines rencontres"}
        </h2>
        {memory && (
          <>
            <button
              type="button"
              className="match-text"
              onClick={() => set(memory)}
            >
              Ma recherche
            </button>
            <button
              type="button"
              className="match-text"
              onClick={() => save(null)}
            >
              Oublier
            </button>
          </>
        )}
        {isFiltering && JSON.stringify(memory) !== JSON.stringify(f) && (
          <button
            type="button"
            className="match-text"
            onClick={() => save(f)}
            title="Sur ce navigateur"
          >
            Mémoriser ici
          </button>
        )}
        {isFiltering && (
          <button type="button" className="match-text" onClick={resetFilters}>
            Tout effacer
          </button>
        )}
      </div>
      {error && <p role="alert">{error}</p>}
    </section>
  );
}

export function Bookmark({ event, model }) {
  const on = model.saved?.includes(event.id);
  return (
    <button
      type="button"
      className="match-mark"
      disabled={!model.saved || model.busy}
      onClick={() => model.toggle(event.id)}
      aria-pressed={!!on}
      aria-label={
        (on ? "Retirer des favoris : " : "Ajouter aux favoris : ") + event.title
      }
      title={on ? "Retirer des favoris" : "Ajouter aux favoris"}
    >
      <svg
        viewBox="0 0 24 24"
        width="20"
        height="20"
        stroke="currentColor"
        strokeWidth="1.8"
        strokeLinejoin="round"
        fill={on ? "currentColor" : "none"}
        aria-hidden="true"
      >
        <path d="M6 3h12a1 1 0 0 1 1 1v17l-7-4.6L5 21V4a1 1 0 0 1 1-1Z" />
      </svg>
    </button>
  );
}

export function ProfileMatches({ uid, edit }) {
  const [model, set] = useState(null);
  useEffect(() => {
    let active = true;
    Promise.all([fetchUpcomingEvents(), call("saved"), call("settings")])
      .then(([events, saved, prefs]) => {
        if (active) set({ events, saved, prefs, uid });
      })
      .catch(() => {
        if (active) set(null);
      });
    return () => {
      active = false;
    };
  }, [uid]);
  if (!model || model.uid !== uid) return null;
  const nextMatch = model.events.find(
    (e) => e.joinedByMe || e.organizerId === uid,
  );
  const favorites = filterGames(model.events, { scope: "favoris" }, model);
  const preferred = filterGames(
    model.events,
    { scope: "profil", open: true },
    model,
  ).filter((e) => !e.joinedByMe && e.organizerId !== uid);
  const target = favorites.find((e) => e.id !== nextMatch?.id) || preferred[0];
  return (
    <section className="match-hub">
      <NextMatch match={nextMatch} />
      <div className="match-stats">
        {["agenda", "favoris", "profil"].map((scope) => (
          <Link key={scope} to={"/?vue=" + scope}>
            <b>{filterGames(model.events, { scope }, model).length}</b>
            <span>{scopes[scope]}</span>
          </Link>
        ))}
      </div>
      {target ? (
        <Link className="match-tip" to={"/events/" + target.id}>
          {covers[target.sport] && (
            <img src={"/home/" + covers[target.sport] + ".webp"} alt="" />
          )}
          <span>
            <small>
              {favorites.includes(target)
                ? "Dans tes favoris"
                : "Selon tes disponibilités"}
            </small>
            <strong>{target.title}</strong>
            {target.place} ·{" "}
            {new Date(target.startsAt).toLocaleString("fr-FR", {
              weekday: "short",
              day: "numeric",
              month: "short",
              hour: "2-digit",
              minute: "2-digit",
            })}
          </span>
          <b aria-hidden="true">↗</b>
        </Link>
      ) : !model.prefs.city || !model.prefs.sport ? (
        <button
          type="button"
          className="match-tip"
          onClick={() => edit("Profil sportif")}
        >
          <span>
            <strong>Où veux-tu jouer ?</strong>Précise ta ville et ton sport
            pour personnaliser tes rencontres.
          </span>
          <b>→</b>
        </button>
      ) : !model.prefs.matches ? (
        <button
          type="button"
          className="match-tip"
          onClick={() => edit("Notifications")}
        >
          <span>
            <strong>Préviens-moi quand une partie se crée</strong>Configure tes
            alertes près de {model.prefs.city}.
          </span>
          <b>→</b>
        </button>
      ) : (
        <Link className="match-tip" to="/events/new">
          Aucune proposition pour ce créneau. Organiser une rencontre →
        </Link>
      )}
    </section>
  );
}
