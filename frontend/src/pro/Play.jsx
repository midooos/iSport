import { useState, useEffect, useRef } from "react";
import { Link } from "react-router-dom";
import Welcome from "../components/Welcome.jsx";
import { Arrow } from "../components/HomeIllustrations.jsx";
import { call } from "./api";
import "./play.css";

const formats = {
  Football: 5,
  Padel: 2,
  Basketball: 3,
  Tennis: 1,
  "Volley-ball": 6,
};
const fold = (s) =>
  s.normalize("NFD").replace(/\p{M}/gu, "").trim().toLowerCase();
const stamp = (s) => Date.parse(s + "Z");
const fmt = (s) =>
  new Intl.DateTimeFormat("fr-FR", {
    weekday: "short",
    day: "numeric",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
    timeZone: "UTC",
  }).format(stamp(s));
const iso = (d) => new Date(d).toISOString().slice(0, 16);
const hour = 3600000,
  day = hour * 24;
const shareLink = (id) => location.origin + "/?partie=" + id;
const rate = (price, size) =>
  (price / size).toLocaleString("fr-FR", { maximumFractionDigits: 3 }) + " DT";
function suggested(now) {
  const evening = stamp(now.slice(0, 10) + "T19:00");
  return iso(
    evening > stamp(now) ? evening : Math.floor(stamp(now) / hour + 1) * hour,
  );
}

function Pitch({ game }) {
  const half = game.capacity / 2;
  return (
    <div className="five-field" aria-label="Composition des équipes">
      {game.teams.map((team, i) => {
        const filled = team.reduce((n, x) => n + x, 0);
        return (
          <div key={i}>
            <b>
              {game.side === (i ? "B" : "A") ? "Vous · " : ""}
              {i ? "B" : "A"} · {filled}/{half}
            </b>
            <div className="five-pins">
              {team.map((n, k) => (
                <span key={k} title={"Groupe de " + n}>
                  <svg
                    viewBox="0 0 24 24"
                    width="17"
                    aria-hidden="true"
                    fill="currentColor"
                  >
                    <circle cx="9" cy="7" r="4" />
                    <circle cx="17" cy="8" r="3" />
                    <path d="M2 20v-2a7 6 0 0114 0v2zm15.6 0v-2q0-3-2.6-5 7-1 7 6v1z" />
                  </svg>
                  {n}
                </span>
              ))}
              {Array.from({ length: half - filled }, (_, k) => (
                <i key={k} title="Place libre">
                  +
                </i>
              ))}
            </div>
          </div>
        );
      })}
    </div>
  );
}

function Game({
  game: g,
  slots,
  seats,
  budget,
  confirm,
  repeat,
  notice,
  busy,
}) {
  const { id, capacity, joined, start, lead, booked, lost } = g;
  const active = !g.cancelled && !g.past,
    member = !!g.seats,
    left = capacity - joined;
  const pitches = slots.filter(
    (s) =>
      s.start === start &&
      fold(s.sport) === fold(g.sport) &&
      fold(s.location).includes(fold(g.location)) &&
      s.price <= capacity * g.budget &&
      (!g.slot_id || s.id === g.slot_id),
  );
  const status = g.cancelled
    ? "Annulée"
    : g.past
      ? "Terminée"
      : booked
        ? "Terrain réservé"
        : lost
          ? "Créneau indisponible"
          : g.name
            ? "Créneau proposé"
            : "Terrain à trouver";
  const title = fmt(start) + " · " + g.location;
  function act(action, label, text, extra = {}) {
    confirm({
      label,
      text: title + "\n" + text,
      body: { action, id, ...extra },
    });
  }
  async function share() {
    const url = shareLink(id);
    try {
      if (navigator.share)
        await navigator.share({
          title: "iSport · " + g.sport,
          text: "On joue ensemble ? " + title,
          url,
        });
      else {
        await navigator.clipboard.writeText(url);
        notice("Invitation copiée · partie #" + id);
      }
    } catch (e) {
      if (e.name !== "AbortError") window.prompt("Copie cette invitation", url);
    }
  }
  return (
    <article className="five-game">
      <div className="five-row">
        <b>
          {g.sport} · #{id}
        </b>
        <span className={"five-pill" + (booked ? " booked" : "")}>
          {status}
        </span>
      </div>
      <h3>
        {fmt(start)}
        {g.end ? " – " + g.end.slice(11, 16) : ""}
      </h3>
      <p>
        {g.name ? g.name + " · " : ""}
        {g.location}
      </p>
      <Pitch game={g} />
      <div className="five-row">
        <strong>
          {joined}/{capacity} confirmés
        </strong>
        <b>
          {!lost && g.price
            ? rate(g.price, capacity) + " / pers."
            : g.budget + " DT max / pers."}
        </b>
      </div>
      <p>
        {left
          ? left +
            " place" +
            (left === 1 ? "" : "s") +
            " à remplir · groupe de " +
            g.fits +
            " max."
          : "Les deux équipes sont complètes."}
      </p>
      {member && (
        <p>
          {lead ? "Capitaine" : "Mon groupe"} · {g.seats} place
          {g.seats > 1 ? "s" : ""} ·{" "}
          {booked
            ? g.price + " DT au total"
            : active
              ? "Aucun terrain réservé"
              : ""}
        </p>
      )}
      {active &&
        !member &&
        (lost || g.fits < seats || budget < g.budget || budget > 5000 ? (
          <p>
            {lost
              ? "Ce créneau n’est plus libre."
              : seats > g.fits
                ? "Pas assez de places dans la même équipe."
                : "Vérifie ton budget par personne."}
          </p>
        ) : (
          <button
            disabled={busy}
            onClick={() =>
              act(
                "join",
                "Rejoindre la partie ?",
                "Je confirme " +
                  seats +
                  " place(s) pour mon groupe, jusqu’à " +
                  g.budget +
                  " DT par personne. Aucun débit.",
                { seats, budget },
              )
            }
          >
            Confirmer {seats} place{seats > 1 ? "s" : ""}
          </button>
        ))}
      {lead && active && lost && (
        <button
          disabled={busy}
          onClick={() =>
            act(
              "detach",
              "Continuer sans ce terrain ?",
              "Tu gardes le groupe et le lieu. Un autre créneau au même horaire pourra être réservé.",
            )
          }
        >
          Continuer sans ce terrain
        </button>
      )}
      {lead &&
        active &&
        !lost &&
        !booked &&
        !left &&
        (!pitches.length ? (
          <p>
            Aucun terrain disponible pour cet horaire. Réessaie plus tard ou
            propose une nouvelle date.
          </p>
        ) : (
          pitches.map((s) => (
            <button
              disabled={busy}
              key={s.id}
              onClick={() =>
                act(
                  "book",
                  "Réserver le terrain ?",
                  s.name +
                    " · " +
                    s.location +
                    " · " +
                    s.price +
                    " DT au total. Règlement sur place.",
                  { slot: s.id, price: s.price },
                )
              }
            >
              Réserver {s.name} · {s.price} DT
            </button>
          ))
        ))}
      {active && member && !lost && !!left && (
        <button onClick={share}>Inviter des joueurs</button>
      )}
      {member && (
        <div className="five-links">
          <button onClick={() => repeat(g)}>Rejouer la semaine suivante</button>
          {lead && active && booked && !g.paid && (
            <button
              disabled={busy}
              onClick={() =>
                act(
                  "release",
                  "Libérer le terrain ?",
                  "La partie restera ouverte sans réservation.",
                )
              }
            >
              Libérer le terrain
            </button>
          )}
          {active && !booked && (
            <button
              disabled={busy}
              onClick={() =>
                lead
                  ? act(
                      "cancel",
                      "Annuler la partie ?",
                      "La partie sera annulée pour tous les groupes.",
                    )
                  : act(
                      "leave",
                      "Quitter la partie ?",
                      "Toutes les places de ton groupe seront libérées.",
                    )
              }
            >
              {lead ? "Annuler la partie" : "Quitter"}
            </button>
          )}
        </div>
      )}
    </article>
  );
}

function Count({ label, n, set, max }) {
  return (
    <div>
      <span>{label}</span>
      <div className="five-step">
        <button
          aria-label={"Réduire " + label}
          disabled={n <= 1}
          onClick={() => set(n - 1)}
        >
          −
        </button>
        <b>{n}</b>
        <button
          aria-label={"Augmenter " + label}
          disabled={n >= max}
          onClick={() => set(n + 1)}
        >
          +
        </button>
      </div>
    </div>
  );
}

export default function Play({ login }) {
  const [invite, setInvite] = useState(
    () =>
      Number(
        new URLSearchParams(location.search).get("partie") ||
          sessionStorage.getItem("play-invite"),
      ) || 0,
  );
  const [open, toggle] = useState(!!invite),
    [mine, tab] = useState(false);
  const [board, setBoard] = useState(null),
    [error, fail] = useState(""),
    [busy, wait] = useState(false),
    [message, notice] = useState("");
  const [sport, choose] = useState(""),
    [side, size] = useState(null),
    [seats, setSeats] = useState(1);
  const [locationText, city] = useState(null),
    [time, at] = useState(""),
    [limit, change] = useState("15");
  const [question, ask] = useState(null);
  const seq = useRef(0),
    dialog = useRef(null),
    pane = useRef(null);
  const game =
    sport || (Object.hasOwn(formats, board?.sport) ? board.sport : "Football");
  const half = side ?? Math.max(formats[game], seats),
    budget = limit === "" ? -1 : Number(limit);
  const place = locationText ?? board?.city ?? "";
  const start = time || (board ? suggested(board.now) : "");
  const valid = Number.isInteger(budget) && budget >= 0 && budget <= 5000;
  function refresh() {
    const id = ++seq.current;
    return call("play")
      .then((data) => {
        if (id === seq.current) {
          setBoard(data);
          fail("");
        }
      })
      .catch((e) => {
        if (id === seq.current) fail(e.message);
      });
  }
  useEffect(() => {
    sessionStorage.removeItem("play-invite");
    if (!open || busy) return;
    const requests = seq;
    const timer = setTimeout(refresh, 0);
    const loop = setInterval(() => {
      if (!document.hidden) refresh();
    }, 25000);
    window.addEventListener("focus", refresh);
    return () => {
      requests.current++;
      clearTimeout(timer);
      clearInterval(loop);
      window.removeEventListener("focus", refresh);
    };
  }, [open, busy]);
  function jump() {
    requestAnimationFrame(() =>
      pane.current?.scrollIntoView({ block: "start" }),
    );
  }
  function switchTab(value) {
    tab(value);
    setInvite(0);
    notice("");
  }
  function confirm(q) {
    ask(q);
    dialog.current.showModal();
  }
  async function submit() {
    dialog.current.close();
    wait(true);
    notice("");
    seq.current++;
    try {
      await call("play", question.body, question.body.action ? "PUT" : "POST");
      switchTab(true);
      notice("Mise à jour enregistrée.");
    } catch (e) {
      notice(e.message);
    } finally {
      wait(false);
      jump();
    }
  }
  function create(slot) {
    const location = slot?.location || place.trim(),
      t = slot?.start || start;
    if (!valid || location.length < 2 || !t) {
      notice("Vérifie le lieu, l’heure et le budget.");
      jump();
      return;
    }
    confirm({
      label: "Lancer la partie ?",
      text:
        game +
        " · " +
        fmt(t) +
        " · " +
        location +
        "\n" +
        half +
        " contre " +
        half +
        " · " +
        budget +
        " DT max. par personne.\nJe confirme " +
        seats +
        " place(s) pour mon groupe. Le lieu sera visible des joueurs. Cette étape ne réserve pas le terrain.",
      body: {
        sport: game,
        start: t,
        location,
        capacity: half * 2,
        budget,
        seats,
        slot: slot?.id,
      },
    });
  }
  function repeat(g) {
    let t = stamp(g.start);
    do {
      t += 7 * day;
    } while (t <= stamp(board.now));
    if (t >= stamp(board.now) + 31 * day) {
      notice("Cette date est à plus de 30 jours.");
      jump();
      return;
    }
    switchTab(false);
    at(iso(t));
    city(g.location);
    choose(g.sport);
    size(g.capacity / 2);
    change(String(g.budget));
    setSeats(1);
    notice(
      "Date préparée pour la semaine suivante. Confirme le nombre de joueurs et le terrain.",
    );
    jump();
  }
  function compatible(x) {
    return (
      valid &&
      fold(x.sport) === fold(game) &&
      fold(x.location).includes(fold(place)) &&
      Math.abs(stamp(x.start) - stamp(start)) <= hour
    );
  }
  const occupied = new Set(
    board?.games.filter((g) => g.seats && !g.cancelled).map((g) => g.start),
  );
  const games =
    board?.games.filter((g) =>
      mine
        ? g.seats
        : invite
          ? g.id === invite
          : !g.seats &&
            !g.lost &&
            !occupied.has(g.start) &&
            compatible(g) &&
            g.capacity === half * 2 &&
            g.budget <= budget &&
            g.fits >= seats,
    ) ?? [];
  const options =
    board?.slots.filter(
      (s) =>
        valid &&
        !occupied.has(s.start) &&
        fold(s.sport) === fold(game) &&
        fold(s.location).includes(fold(place)) &&
        s.price <= budget * half * 2,
    ) ?? [];
  const slots = options.filter(compatible);
  const next = slots.length
    ? null
    : options.sort(
        (a, b) =>
          Math.abs(stamp(a.start) - stamp(start)) -
          Math.abs(stamp(b.start) - stamp(start)),
      )[0];
  return (
    <section className="five">
      <header className="five-cover">
        <div>
          <span>
            <Welcome login={login} />
          </span>
          <h1>
            On joue <em>ce soir ?</em>
          </h1>
          <p>
            Seul ou avec tes amis, trouve les joueurs qui manquent. Ton groupe
            reste dans la même équipe.
          </p>
          <div className="five-actions">
            <button
              aria-expanded={open}
              onClick={() => {
                toggle(!open);
                if (!open) jump();
              }}
            >
              {open ? "Retour aux rencontres" : "Trouver ma partie"} <Arrow />
            </button>
            <Link to="/events/new">Proposer une rencontre</Link>
          </div>
        </div>
      </header>
      {open && (
        <section ref={pane} className="five-panel">
          <div className="five-row">
            <h2>Match express</h2>
            <div className="five-tabs">
              <button
                aria-pressed={!mine && !invite}
                onClick={() => switchTab(false)}
              >
                Trouver
              </button>
              <button aria-pressed={mine} onClick={() => switchTab(true)}>
                Mes parties
              </button>
            </div>
          </div>
          {message && (
            <p className="five-note" role="status">
              {message}
            </p>
          )}
          {error && (
            <p role="alert">
              {error} <button onClick={refresh}>Réessayer</button>
            </p>
          )}
          {!board && !error && <p role="status">Recherche des parties…</p>}
          {board && (
            <>
              {!mine && (
                <>
                  <form
                    className="five-code"
                    onSubmit={(e) => {
                      e.preventDefault();
                      const n = Number(
                        new FormData(e.currentTarget)
                          .get("invite")
                          .trim()
                          .match(/(\d+)$/)?.[1],
                      );
                      if (n) {
                        setInvite(n);
                        notice("");
                      } else notice("Entre un numéro de partie.");
                    }}
                  >
                    <input
                      aria-label="Invitation"
                      name="invite"
                      placeholder="N° de partie ou lien"
                      maxLength="255"
                    />
                    <button>Ouvrir</button>
                    {invite > 0 && (
                      <button type="button" onClick={() => switchTab(false)}>
                        Fermer #{invite}
                      </button>
                    )}
                  </form>
                  <div className="five-form">
                    {!invite && (
                      <>
                        <label>
                          Sport
                          <select
                            value={game}
                            onChange={(e) => {
                              choose(e.target.value);
                              size(formats[e.target.value]);
                              setSeats(
                                Math.min(seats, formats[e.target.value]),
                              );
                            }}
                          >
                            {Object.keys(formats).map((k) => (
                              <option key={k}>{k}</option>
                            ))}
                          </select>
                        </label>
                        <label>
                          Ville ou quartier
                          <input
                            maxLength="200"
                            placeholder="Ex. Ariana"
                            value={place}
                            onChange={(e) => city(e.target.value)}
                          />
                        </label>
                        <label>
                          Heure de Tunis · ± 1 h
                          <input
                            type="datetime-local"
                            value={start}
                            min={board.now.slice(0, 16)}
                            max={iso(stamp(board.now) + 30 * day)}
                            onChange={(e) => at(e.target.value)}
                          />
                        </label>
                        <Count
                          label="Par équipe"
                          n={half}
                          set={(v) => {
                            size(v);
                            setSeats(Math.min(seats, v));
                          }}
                          max={11}
                        />
                      </>
                    )}
                    <Count
                      label="Moi et mes amis"
                      n={seats}
                      set={setSeats}
                      max={invite ? 11 : half}
                    />
                    <label>
                      DT max / joueur
                      <input
                        value={limit}
                        type="number"
                        min="0"
                        max="5000"
                        onChange={(e) => change(e.target.value)}
                      />
                    </label>
                  </div>
                  <p className="five-caption">
                    Un représentant confirme les places de son groupe. Les
                    équipes peuvent se rééquilibrer sans vous séparer.
                  </p>
                </>
              )}
              <div className="five-row">
                <h3>
                  {mine
                    ? "Mes parties"
                    : invite
                      ? "Invitation #" + invite
                      : "Parties compatibles"}{" "}
                  · {games.length}
                </h3>
                <button className="five-reload" onClick={refresh}>
                  Actualiser
                </button>
              </div>
              {games.length === 0 && (
                <p className="five-empty">
                  {mine
                    ? "Pas encore de partie. Ouvre Trouver pour former une équipe."
                    : invite
                      ? "Invitation indisponible ou expirée."
                      : !valid
                        ? "Choisis un budget entre 0 et 5 000 DT."
                        : "Pas encore de partie pour ton groupe. Lance la première et invite tes amis."}
                </p>
              )}
              <div className="five-grid">
                {games.map((g) => (
                  <Game
                    key={g.id}
                    game={g}
                    {...{ seats, budget, confirm, repeat, notice, busy }}
                    slots={board.slots}
                  />
                ))}
              </div>
              {!mine && !invite && (
                <>
                  <div className="five-row">
                    <h3>Terrains libres · {slots.length}</h3>
                    <button disabled={busy} onClick={() => create()}>
                      Lancer sans terrain
                    </button>
                  </div>
                  {!slots.length && (
                    <p>
                      Pas de créneau compatible pour le moment. Tu peux déjà
                      former les équipes.
                    </p>
                  )}
                  <div className="five-grid">
                    {next && (
                      <button
                        onClick={() => {
                          at(next.start);
                          jump();
                        }}
                      >
                        Autre horaire · {next.name} · {fmt(next.start)} ·{" "}
                        {rate(next.price, 2 * half)} / joueur
                      </button>
                    )}
                    {slots.map((s) => (
                      <article className="five-game" key={s.id}>
                        <h3>{s.name}</h3>
                        <p>
                          {s.location} · {fmt(s.start)} – {s.end.slice(11, 16)}
                        </p>
                        <strong>
                          {rate(s.price, 2 * half)} / joueur à effectif complet
                        </strong>
                        <button disabled={busy} onClick={() => create(s)}>
                          Proposer ce créneau · {s.price} DT
                        </button>
                      </article>
                    ))}
                  </div>
                </>
              )}
            </>
          )}
        </section>
      )}
      <dialog
        ref={dialog}
        className="five-confirm"
        aria-label={question?.label}
      >
        <h2>{question?.label}</h2>
        <p>{question?.text}</p>
        <div className="five-row">
          <button onClick={() => dialog.current.close()}>Retour</button>
          <button disabled={busy} onClick={submit}>
            Confirmer
          </button>
        </div>
      </dialog>
    </section>
  );
}
