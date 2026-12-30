import { useState, useRef } from "react";
import { call } from "./api";
import { SPORTS } from "../utils/sports";
export function Panel({ eyebrow, title, children, picture = "tennis" }) {
  return (
    <header className={"pilot-cover scene-" + picture}>
      <div>
        <small>{eyebrow}</small>
        <h1>{title}</h1>
        <p>{children}</p>
      </div>
    </header>
  );
}
export function Tabs({ labels, value, onChange }) {
  return (
    <div className="pilot-tabs">
      {labels.map((x) => (
        <button
          type="button"
          key={x}
          aria-pressed={value === x}
          onClick={() => onChange(x)}
        >
          {x}
        </button>
      ))}
    </div>
  );
}
export function Sport({ any = false, ...props }) {
  return (
    <select name="sport" aria-label="Sport" {...props}>
      {any && <option value="">Tous les sports</option>}
      {SPORTS.map((x) => (
        <option key={x}>{x}</option>
      ))}
    </select>
  );
}
export function Report({ kind, id }) {
  const dialog = useRef(null);
  const [info, set] = useState(""),
    [sent, done] = useState(false),
    [busy, lock] = useState(false);
  async function submit(e) {
    e.preventDefault();
    const reason = new FormData(e.currentTarget).get("reason");
    lock(true);
    try {
      await call("reports", { id, kind, reason });
      dialog.current.close();
      done(true);
    } catch (e) {
      set(e.message);
    } finally {
      lock(false);
    }
  }
  return (
    <>
      <button
        type="button"
        className="pilot-flag"
        disabled={sent}
        onClick={() => dialog.current.showModal()}
      >
        {sent ? "Signalé" : "Signaler"}
      </button>
      <dialog className="pilot-dialog pilot" ref={dialog} aria-label="Signaler">
        <form onSubmit={submit}>
          <h2>Faire un signalement</h2>
          <p>
            La modération recevra ton pseudo, le contenu signalé et ton
            explication.
          </p>
          <label>
            Que s’est-il passé ?
            <textarea
              name="reason"
              minLength={5}
              required
              maxLength={350}
              rows={4}
            />
          </label>
          {info && <p role="alert">{info}</p>}
          <div className="pilot-actions">
            <button disabled={busy}>Envoyer</button>
            <button
              type="button"
              className="soft"
              onClick={() => dialog.current.close()}
            >
              Fermer
            </button>
          </div>
        </form>
      </dialog>
    </>
  );
}
export function Attendance({ event, user, player }) {
  const [present, set] = useState(player.present),
    [busy, lock] = useState(false),
    [error, fail] = useState("");
  const [now] = useState(() =>
    new Date(Date.now() + 3600000).toISOString().slice(0, 16),
  );
  if (event.startsAt > now || player.id === event.organizerId) return null;
  if (user.id !== event.organizerId)
    return player.id === user.id && present != null ? (
      <small>{present ? "Présence confirmée" : "Absence indiquée"}</small>
    ) : null;
  async function mark(present) {
    lock(true);
    fail("");
    try {
      set(
        (
          await call("events/" + event.id + "/attendance", {
            id: player.id,
            present,
          })
        ).present,
      );
    } catch (e) {
      fail(e.message);
    } finally {
      lock(false);
    }
  }
  return (
    <div className="pilot pilot-days">
      {["Absent", "Présent"].map((v, i) => (
        <button
          disabled={busy || present === i}
          key={v}
          aria-pressed={present === i}
          onClick={() => mark(i)}
        >
          {v}
        </button>
      ))}
      {error && <span role="alert">{error}</span>}
    </div>
  );
}
export function Urgent({ event, user, participate }) {
  const [text, set] = useState(""),
    [friends, list] = useState(null);
  const owner = user.id === event.organizerId;
  const run = async (task, msg) => {
    try {
      const x = await task();
      set(typeof msg === "function" ? msg(x) : msg);
    } catch (e) {
      set(e.message);
    }
  };
  const [instant] = useState(() =>
    new Date(Date.now() + 3600000).toISOString().slice(0, 16),
  );
  if (event.startsAt <= instant) return null;
  return (
    <div className="pilot pilot-quick">
      <div className="pilot-actions">
        {owner && event.max > event.joined && (
          <button
            onClick={() =>
              run(
                () => call("events/" + event.id + "/urgent", {}),
                (x) =>
                  "Recherche lancée · " +
                  x.count +
                  " joueur(s) disponible(s) prévenu(s).",
              )
            }
          >
            Il nous manque un joueur
          </button>
        )}
        {(owner || event.joinedByMe) && (
          <button
            className="soft"
            onClick={() =>
              run(
                async () =>
                  list(
                    (await call("players")).filter(
                      (x) => x.outgoing === "friend",
                    ),
                  ),
                "",
              )
            }
          >
            Inviter un ami
          </button>
        )}
        {!event.joinedByMe && event.max <= event.joined && (
          <button onClick={participate}>
            {event.waiting
              ? "Quitter la liste d’attente"
              : "Rejoindre la liste d’attente"}
          </button>
        )}
        <button
          type="button"
          className="soft"
          onClick={() =>
            run(
              () =>
                navigator.clipboard.writeText(
                  window.location.origin + "/events/" + event.id,
                ),
              "Lien copié. Partage-le avec ton équipe.",
            )
          }
        >
          Copier le lien
        </button>
        {!owner && <Report kind="event" id={event.id} />}
      </div>
      {event.max <= event.joined && !event.joinedByMe && (
        <p>
          En liste d’attente, tu seras inscrit automatiquement si une place se
          libère.
        </p>
      )}
      {friends && (
        <div className="pilot-actions">
          {!friends.length && (
            <p>Ajoute des amis dans Joueurs pour les inviter.</p>
          )}
          {friends.map((f) => (
            <button
              key={f.id}
              onClick={() =>
                run(
                  () => call("events/" + event.id + "/invite", { id: f.id }),
                  "Invitation transmise à " + f.login + ".",
                )
              }
            >
              {f.login}
            </button>
          ))}
        </div>
      )}
      {text && <p role="status">{text}</p>}
    </div>
  );
}
