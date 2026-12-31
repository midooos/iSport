import PlayerName from "../pro/PlayerName";
import { useState, useEffect } from "react";
import { Link } from "react-router-dom";
import { call } from "./api";
import { Panel, Sport, Tabs, Report } from "./Common";
import { days, usePanel } from "./usePanel";
const levels = [
  "Débutant",
  "Loisir",
  "Intermédiaire",
  "Confirmé",
  "Compétition",
];
export function Preferences({ tab }) {
  const [s, set] = useState(null),
    [busy, lock] = useState(false),
    [error, fail] = useState(""),
    [info, show] = useState("");
  useEffect(() => {
    call("settings")
      .then(set)
      .catch((e) => fail(e.message));
  }, []);
  if (!s) return <p role="status">{error || "Chargement…"}</p>;
  const edit = (name, value) => {
    set({ ...s, [name]: value });
    show("");
  };
  const bind = (name) => ({
    value: s[name],
    onChange: (e) => edit(name, e.target.value),
  });
  const option = (name, title, description) => (
    <label className="switch-line">
      <span>
        <b>{title}</b>
        <small>{description}</small>
      </span>
      <input
        type="checkbox"
        role="switch"
        checked={s[name]}
        onChange={(e) => edit(name, e.target.checked)}
      />
    </label>
  );
  async function save(e) {
    e.preventDefault();
    fail("");
    show("");
    if (s.matches && !s.city.trim()) {
      fail(
        "Précise ta ville dans Profil sportif pour recevoir les alertes locales.",
      );
      return;
    }
    lock(true);
    try {
      set(await call("settings", s, "PUT"));
      show("Préférences enregistrées.");
      window.dispatchEvent(
        new CustomEvent("pilot:live", { detail: { kind: "prefs" } }),
      );
    } catch (e) {
      fail(e.message);
    } finally {
      lock(false);
    }
  }
  return (
    <form className="pilot pilot-settings" onSubmit={save}>
      {tab === "Profil sportif" ? (
        <>
          <h2>Ton profil sportif</h2>
          <div className="pilot-fields">
            <label>
              Ville ou quartier
              <input {...bind("city")} maxLength={55} placeholder="Bizerte" />
            </label>
            <label>
              Sport préféré
              <Sport any {...bind("sport")} />
            </label>
            <label>
              Niveau
              <select {...bind("level")}>
                {levels.map((x) => (
                  <option key={x}>{x}</option>
                ))}
              </select>
            </label>
            <label>
              Disponible à partir de
              <input type="time" required {...bind("hour")} />
            </label>
          </div>
          <label>
            Quelques mots sur toi
            <textarea
              maxLength={180}
              {...bind("bio")}
              placeholder="Gardien disponible pour un foot le week-end…"
            />
          </label>
          <fieldset>
            <legend>Jours disponibles</legend>
            <div className="pilot-days">
              {[1, 2, 3, 4, 5, 6, 0].map((i) => (
                <button
                  key={i}
                  type="button"
                  aria-pressed={s.days.includes(i)}
                  onClick={() =>
                    edit(
                      "days",
                      s.days.includes(i)
                        ? s.days.filter((v) => v !== i)
                        : [...s.days, i],
                    )
                  }
                >
                  {days[i]}
                </button>
              ))}
            </div>
            <small>
              Sans jour sélectionné, tous les créneaux te sont proposés.
            </small>
          </fieldset>
          {option(
            "visible",
            "Apparaître dans Joueurs",
            "Les membres pourront voir ta fiche, tes disponibilités et ta photo, y compris dans les discussions. Ton e-mail reste privé.",
          )}
          {s.visible &&
            option(
              "showAttendance",
              "Partager mon assiduité",
              "Affiche seulement le nombre de présences sur les rencontres renseignées par les organisateurs.",
            )}
        </>
      ) : (
        <>
          <h2>Notifications dans iSport</h2>
          {option(
            "messages",
            "Messages",
            "Compteurs des discussions de tes rencontres.",
          )}
          {option(
            "updates",
            "Rencontres",
            "Inscriptions, changements et annulations.",
          )}
          {option(
            "social",
            "Amis",
            "Demandes d’amis et invitations aux rencontres.",
          )}
          {option(
            "matches",
            "Un joueur manque près de toi",
            "Selon ta ville, ton sport et tes disponibilités.",
          )}
          <small>
            Les confirmations de réservation et les décisions de modération
            restent visibles. Les alertes sont intégrées au site.
          </small>
        </>
      )}
      {info && (
        <p role="status" className="pilot-ok">
          {info}
        </p>
      )}
      {error && (
        <p role="alert" className="pilot-error">
          {error}
        </p>
      )}
      <button disabled={busy}>Enregistrer mes préférences</button>
    </form>
  );
}
function clean(x) {
  return (x || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .trim();
}
export default function Players() {
  const [tab, choose] = useState("Découvrir"),
    [q, search] = useState(""),
    [sport, pick] = useState(""),
    [level, levelPick] = useState("");
  const { data, busy, status, act } = usePanel("players");
  const items = data?.filter((p) =>
    tab === "Bloqués"
      ? p.outgoing === "blocked"
      : p.outgoing !== "blocked" &&
        (tab === "Mes amis"
          ? p.outgoing === "friend"
          : tab === "Invitations"
            ? p.outgoing === "pending" || p.incoming === "pending"
            : (!sport || sport === p.sport) &&
              (!level || level === p.level) &&
              clean(q)
                .split(/\s+/)
                .every((term) =>
                  clean([p.login, p.city, p.sport, p.level].join(" ")).includes(
                    term,
                  ),
                )),
  );
  const action = (p, key, text, soft = false) => (
    <button
      disabled={busy}
      className={soft ? "soft" : ""}
      onClick={() =>
        act(
          () => call("players", { id: p.id, action: key }),
          text + " · demande traitée.",
        )
      }
    >
      {text}
    </button>
  );
  return (
    <div className="pilot">
      <Panel eyebrow="Communauté" title="Joueurs" picture="football">
        Trouve des partenaires dans ta ville et invite-les à jouer.
      </Panel>
      <Tabs
        labels={["Découvrir", "Mes amis", "Invitations", "Bloqués"]}
        value={tab}
        onChange={choose}
      />
      {tab === "Découvrir" && (
        <div className="pilot-search">
          <input
            aria-label="Ville ou pseudo"
            placeholder="Ville, sport ou pseudo"
            value={q}
            onChange={(e) => search(e.target.value)}
          />
          <Sport any value={sport} onChange={(e) => pick(e.target.value)} />
          <select
            aria-label="Niveau"
            value={level}
            onChange={(e) => levelPick(e.target.value)}
          >
            <option value="">Tous niveaux</option>
            {levels.map((x) => (
              <option key={x}>{x}</option>
            ))}
          </select>
        </div>
      )}
      {status}
      {tab === "Découvrir" && items && (
        <div className="match-result">
          <h2 aria-live="polite">
            {items.length} joueur{items.length === 1 ? "" : "s"}
          </h2>
          {(q || sport || level) && (
            <button
              className="soft"
              type="button"
              onClick={() => {
                pick("");
                levelPick("");
                search("");
              }}
            >
              Effacer les filtres
            </button>
          )}
        </div>
      )}
      {items?.length === 0 && (
        <div className="pilot-box">
          <h2>
            {tab === "Découvrir"
              ? "Aucun joueur pour ces critères"
              : "Cette liste est vide"}
          </h2>
          <p>
            Rends ta fiche visible pour que les autres joueurs puissent te
            retrouver.
          </p>
          <Link to="/profile#sport">Configurer mon profil sportif →</Link>
        </div>
      )}
      <div className="pilot-grid">
        {items?.map((p) => (
          <article className="pilot-box" key={p.id}>
            <div className="player-line">
              <span>{Array.from(p.login)[0]}</span>
              <div>
                <h2><PlayerName id={p.id} login={p.login} compact /></h2>
                <p>{[p.city, p.sport, p.level].filter(Boolean).join(" · ")}</p>
              </div>
            </div>
            {p.bio && <p>{p.bio}</p>}
            {p.attendance?.total > 0 && (
              <p>
                Présences confirmées par les organisateurs ·{" "}
                {p.attendance.attended} / {p.attendance.total}
              </p>
            )}
            {p.days?.length > 0 && (
              <b>
                {p.days.map((v) => days[v]).join(" · ")} dès {p.hour}
              </b>
            )}
            <div className="pilot-actions">
              {p.outgoing === "blocked" ? (
                action(p, "unblock", "Débloquer")
              ) : (
                <>
                  {p.outgoing === "friend" ? (
                    action(p, "remove", "Retirer des amis", true)
                  ) : p.incoming === "pending" ? (
                    <>
                      {action(p, "accept", "Accepter")}
                      {action(p, "remove", "Refuser", true)}
                    </>
                  ) : p.outgoing === "pending" ? (
                    action(p, "remove", "Annuler la demande", true)
                  ) : (
                    action(p, "invite", "Ajouter")
                  )}
                  {action(p, "block", "Bloquer", true)}
                  <Report kind="player" id={p.id} />
                </>
              )}
            </div>
          </article>
        ))}
      </div>
    </div>
  );
}
