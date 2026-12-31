import { fold } from "./discover";
import { getToken } from "../services/api.js";
import { useState, useEffect } from "react";
import { Panel, Sport, Report, Tabs } from "./Common";
import { usePanel, dateTime } from "./usePanel";
import { call } from "./api";
import { upload } from "./upload";
const sports = {
  Football: "football",
  Padel: "padel",
  Tennis: "tennis",
  Basketball: "basket",
};
const names = {
  pending: "En attente",
  active: "Validé",
  rejected: "Refusé",
  confirmed: "Activé",
};
function picture(v) {
  return v.photo
    ? "/api/venues/" + v.id + "/photo"
    : "/home/" + (sports[v.sport] || "court") + ".webp";
}
function VenuePhoto({ venue }) {
  const [url, setUrl] = useState("");
  const path = picture(venue);
  useEffect(() => {
    if (!venue.photo) return;
    let src;
    const request = new AbortController();
    fetch(path, {
      headers: { Authorization: "Bearer " + getToken() },
      signal: request.signal,
    })
      .then((r) => (r.ok ? r.blob() : null))
      .then((blob) => {
        if (blob && !request.signal.aborted) {
          src = URL.createObjectURL(blob);
          setUrl(src);
        }
      })
      .catch(() => {});
    return () => {
      request.abort();
      if (src) URL.revokeObjectURL(src);
    };
  }, [path, venue.photo]);
  return <img alt="" src={venue.photo ? url || "/home/court.webp" : path} />;
}
function vals(form) {
  return Object.fromEntries(new FormData(form));
}
function Slots({ place: v, items, act, busy, now }) {
  const control = (s, key, label, info, soft = false) => (
    <button
      className={soft ? "soft" : ""}
      disabled={busy}
      onClick={() =>
        act(() => call("slots", { id: s.id, action: key }, "PUT"), info)
      }
    >
      {label}
    </button>
  );
  return (
    <div className="slot-list">
      {items.length === 0 && <p>Pas de créneau disponible.</p>}
      {items.map((s) => (
        <div className="slot" key={s.id}>
          <div>
            <b>
              {dateTime(s.start)} – {s.end.slice(11)}
            </b>
            <p>
              {s.price} DT ·{" "}
              {s.closed
                ? "Fermé"
                : s.paid
                  ? "Réglé sur place"
                  : s.mine
                    ? "Réservé pour toi"
                    : s.reserved
                      ? "Réservé" + (v.own ? " par " + s.login : "")
                      : s.start <= now
                        ? "Passé"
                        : "Libre"}
            </p>
          </div>
          <div className="pilot-actions">
            {s.start > now &&
              !s.reserved &&
              !s.closed &&
              !v.own &&
              control(
                s,
                "book",
                "Réserver",
                "Créneau réservé. Règlement sur place.",
              )}
            {s.start > now &&
              !s.reserved &&
              !s.closed &&
              v.own &&
              control(s, "close", "Fermer", "Créneau fermé.", true)}
            {s.start > now &&
              s.reserved &&
              !s.paid &&
              (v.own || s.mine) &&
              control(s, "cancel", "Annuler", "Réservation annulée.", true)}
            {v.own &&
              s.reserved &&
              !s.paid &&
              control(
                s,
                "pay",
                "Marquer réglé",
                "Règlement sur place enregistré.",
              )}
          </div>
        </div>
      ))}
    </div>
  );
}
function Manage({ v, data, act, busy }) {
  const booked = v.slots.filter((s) => s.reserved);
  const paid = booked.filter((s) => s.paid).reduce((n, s) => n + s.price, 0);
  const offers = data.orders.filter((o) => o.venue === v.id);
  const pro = offers.some(
    (o) =>
      o.product === "Pro" && o.status === "confirmed" && o.untilDay >= data.day,
  );
  const [product, setProduct] = useState("Pro");
  const [img, refresh] = useState(0);
  async function pictureChange(e) {
    const file = e.target.files[0];
    if (file)
      await act(async () => {
        const res = await upload("venues/" + v.id + "/photo", file);
        if (!res.ok) throw Error("Photo refusée.");
        refresh((x) => x + 1);
      }, "Photo enregistrée.");
  }
  function add(e) {
    e.preventDefault();
    const f = e.currentTarget,
      fields = vals(f);
    act(
      () =>
        call("slots", {
          id: v.id,
          start: fields.start,
          minutes: +fields.minutes,
        }),
      "Créneau publié.",
    ).then((ok) => {
      if (ok) f.reset();
    });
  }
  function save(e) {
    e.preventDefault();
    const f = vals(e.currentTarget);
    act(
      () =>
        call(
          "venues",
          { id: v.id, ...f, price: +f.price, discount: +f.discount },
          "PUT",
        ),
      "Tarifs mis à jour pour les prochains créneaux publiés.",
    );
  }
  const teams=booked.filter(x=>x.viaPlay);
  const occupied =
    (100 * booked.length) /
    Math.max(1, v.slots.filter((x) => !x.closed).length);
  return (
    <article className="pilot-box venue-editor">
      <div className="venue-heading">
        <VenuePhoto key={img} venue={v} />
        <div>
          <small>
            {names[v.status]} {pro ? "· Pro" : ""}
          </small>
          <h2>{v.name}</h2>
          <p>
            {v.sport} · {v.location}
          </p>
        </div>
      </div>
      <label>
        Photo du terrain
        <input
          type="file"
          accept="image/png,image/jpeg,image/webp"
          onChange={pictureChange}
        />
      </label>
      {v.status === "active" ? (
        <>
          <div className="pilot-metrics">
            <div>
              <b>{booked.length}</b>Réservations
            </div>
            <div>
              <b>{paid} DT</b>Règlements déclarés
            </div>
            <div><b>{teams.length} · {teams.reduce((n,x)=>n+x.price,0)} DT</b>Match express · valeur réservée</div>
            {pro && (
              <>
                <div>
                  <b>{Math.round(occupied)} %</b>Occupation des créneaux
                </div>
                <div>
                  <b>
                    {booked
                      .filter((s) => !s.paid)
                      .reduce((n, s) => n + s.price, 0)}{" "}
                    DT
                  </b>
                  À encaisser
                </div>
              </>
            )}
          </div>
          {pro && <WeekReport venue={v} now={data.now} />}
          <details>
            <summary>Tarif et promotion</summary>
            <form onSubmit={save}>
              <div className="pilot-fields">
                <label>
                  Prix par créneau (DT)
                  <input
                    name="price"
                    type="number"
                    defaultValue={v.price}
                    min="1"
                    max="5000"
                    required
                  />
                </label>
                <label>
                  Remise (%)
                  <input
                    name="discount"
                    type="number"
                    defaultValue={v.discount}
                    min="0"
                    max="90"
                  />
                </label>
                <label>
                  Nom de l’offre
                  <input name="offer" maxLength={80} defaultValue={v.offer} />
                </label>
                <label>
                  Fin de l’offre
                  <input
                    name="untilDay"
                    type="date"
                    defaultValue={v.untilDay}
                    min={data.day}
                  />
                </label>
              </div>
              <small>Les créneaux déjà publiés gardent leur prix.</small>
              <button disabled={busy}>Enregistrer le tarif</button>
            </form>
          </details>
          <details>
            <summary>Ajouter un créneau</summary>
            <form onSubmit={add}>
              <div className="pilot-fields">
                <label>
                  Début à Tunis
                  <input
                    name="start"
                    type="datetime-local"
                    min={data.now}
                    required
                  />
                </label>
                <label>
                  Durée en minutes
                  <input
                    name="minutes"
                    type="number"
                    min="30"
                    max="240"
                    defaultValue="60"
                    required
                  />
                </label>
              </div>
              <button disabled={busy}>Publier le créneau</button>
            </form>
          </details>
          <details open>
            <summary>Planning · {v.slots.length} créneau(x)</summary>
            <Slots
              place={v}
              act={act}
              busy={busy}
              items={v.slots}
              now={data.now}
            />
          </details>
          <details>
            <summary>Offres partenaires</summary>
            <p>
              Essai sans débit. Une demande passe par la validation de l’équipe
              iSport.
            </p>
            <form
              onSubmit={(e) => {
                e.preventDefault();
                act(
                  () =>
                    call("orders", {
                      id: v.id,
                      product,
                      label: vals(e.currentTarget).label || "",
                    }),
                  "Demande envoyée à l’administration.",
                );
              }}
            >
              <label>
                Service
                <select
                  value={product}
                  onChange={(e) => setProduct(e.target.value)}
                >
                  <option value="Pro">
                    Pro · Statistiques avancées · 39 DT / 30 jours
                  </option>
                  <option value="Visibilité">
                    Mise en avant · 20 DT / 7 jours
                  </option>
                  <option value="Tournoi">
                    Annonce de tournoi · 50 DT / jour
                  </option>
                  <option value="Publicité">
                    Sponsor local · 7 jours sur devis
                  </option>
                </select>
              </label>
              {["Publicité", "Tournoi"].includes(product) && (
                <label>
                  Texte à publier
                  <input name="label" minLength={4} maxLength={100} required />
                </label>
              )}
              <button disabled={busy}>Demander un essai gratuit</button>
            </form>
            {offers.map((o) => (
              <p key={o.id}>
                {o.product} · {names[o.status]}{" "}
                {o.untilDay && "jusqu’au " + o.untilDay}
              </p>
            ))}
          </details>
        </>
      ) : (
        <p>
          Seuls les terrains validés par l’administration sont ouverts aux
          réservations.
        </p>
      )}
    </article>
  );
}
export default function Venues() {
  const [tab, choose] = useState("Réserver"),
    [town, city] = useState(""),
    [sport, pick] = useState(""),
    [when, date] = useState(""),
    [limit, budget] = useState(""),
    [after, hour] = useState(""),
    [free, onlyFree] = useState(false);
  const { data, busy, status, act } = usePanel("venues");
  function submit(e) {
    e.preventDefault();
    const form = e.currentTarget,
      fields = vals(form);
    act(
      () => call("venues", { ...fields, price: +fields.price }),
      "Terrain envoyé pour validation.",
    ).then((ok) => {
      if (ok) form.reset();
    });
  }
  const filtering = !!(town || sport || when || after || limit || free);
  const reset = () => {
    city("");
    pick("");
    date("");
    hour("");
    budget("");
    onlyFree(false);
  };
  const available = (slot) =>
    slot.start > data.now &&
    !slot.closed &&
    slot.start.startsWith(when) &&
    (!after || slot.start.slice(11, 16) >= after) &&
    (!limit || slot.price <= Number(limit)) &&
    (!free || !slot.reserved);
  const places = data?.places.filter((v) => {
    if (tab === "Mon club") return v.own;
    if (tab === "Mes réservations") return v.slots.some((slot) => slot.mine);
    const description = fold([v.name, v.location, v.sport].join(" "));
    return (
      v.status === "active" &&
      (!sport || v.sport === sport) &&
      fold(town)
        .split(/\s+/)
        .every((term) => description.includes(term)) &&
      (!(when || after || limit || free) ||
        v.slots.some((slot) => available(slot) && !slot.reserved))
    );
  });
  return (
    <div className="pilot">
      <Panel title="Terrains" eyebrow="Clubs partenaires" picture="padel">
        Choisis un créneau et réserve ta place. Horaires de Tunis.
      </Panel>
      <Tabs
        labels={["Réserver", "Mes réservations", "Mon club"]}
        value={tab}
        onChange={choose}
      />
      <div className="action-feedback">{status}</div>
      {tab === "Réserver" && (
        <>
          <div className="pilot-search">
            <input
              aria-label="Ville ou terrain"
              placeholder="Ville ou terrain"
              value={town}
              onChange={(e) => city(e.target.value)}
            />
            <Sport any value={sport} onChange={(e) => pick(e.target.value)} />
            <input
              aria-label="Date"
              type="date"
              min={data?.day}
              value={when}
              onChange={(e) => date(e.target.value)}
            />
          </div>
          <div className="pilot-search">
            <label>
              À partir de
              <input
                type="time"
                value={after}
                onChange={(e) => hour(e.target.value)}
              />
            </label>
            <label>
              Budget par créneau (DT)
              <input
                type="number"
                placeholder="Sans plafond"
                min="1"
                value={limit}
                onChange={(e) => budget(e.target.value)}
              />
            </label>
            <button
              type="button"
              className={free ? "" : "soft"}
              aria-pressed={free}
              onClick={() => onlyFree(!free)}
            >
              Créneaux libres
            </button>
          </div>
          {data && (
            <div className="match-result">
              <h2 aria-live="polite">
                {places.length} terrain{places.length === 1 ? "" : "s"}
              </h2>
              {filtering && (
                <button className="soft" type="button" onClick={reset}>
                  Effacer les filtres
                </button>
              )}
            </div>
          )}
          {data?.sponsors.map((x) => (
            <div className="pilot-ok" key={x.id}>
              <b>Partenaire · {x.name}</b> — {x.label}
            </div>
          ))}
        </>
      )}
      {tab === "Mon club" && (
        <>
          <details className="pilot-box" open={!places?.length}>
            <summary>Inscrire mon terrain</summary>
            <form onSubmit={submit}>
              <div className="pilot-fields">
                <label>
                  Nom du terrain
                  <input name="name" required maxLength={70} />
                </label>
                <label>
                  Adresse et ville
                  <input name="location" required maxLength={130} />
                </label>
                <label>
                  Sport
                  <Sport />
                </label>
                <label>
                  Tarif par créneau (DT)
                  <input
                    type="number"
                    name="price"
                    required
                    min={1}
                    max={5000}
                  />
                </label>
              </div>
              <button disabled={busy}>Demander la validation</button>
            </form>
          </details>
          {places?.map((v) => (
            <Manage key={v.id} v={v} data={data} act={act} busy={busy} />
          ))}
        </>
      )}
      {tab !== "Mon club" && (
        <>
          {places?.length === 0 && (
            <article className="pilot-box">
              <h2>
                {tab === "Réserver"
                  ? filtering
                    ? "Aucun terrain pour ces critères"
                    : "Aucun terrain disponible pour le moment"
                  : "Aucune réservation pour le moment"}
              </h2>
              {tab === "Réserver" ? (
                <>
                  <p>
                    Tu gères un terrain ? Propose tes créneaux à la communauté
                    après validation.
                  </p>
                  <button onClick={() => choose("Mon club")}>
                    Inscrire mon terrain
                  </button>
                </>
              ) : (
                <button onClick={() => choose("Réserver")}>
                  Trouver un créneau
                </button>
              )}
            </article>
          )}
          <div className="pilot-grid">
            {places?.map((v) => (
              <article key={v.id} className="pilot-box venue-card">
                <VenuePhoto venue={v} />
                <small>
                  {v.boostUntil >= data.day ? "Sponsorisé · " : ""}
                  {v.sport} · Tarif de base {v.price} DT
                </small>
                <h2>{v.name}</h2>
                <p>{v.location}</p>
                {v.discount > 0 && v.untilDay >= data.day && (
                  <b>
                    {v.offer} · −{v.discount} % sur les créneaux en promotion
                  </b>
                )}
                <Slots
                  place={v}
                  items={v.slots.filter((x) =>
                    tab === "Mes réservations" ? x.mine : available(x),
                  )}
                  act={act}
                  busy={busy}
                  now={data.now}
                />
                {!v.own && <Report kind="venue" id={v.id} />}
              </article>
            ))}
          </div>
        </>
      )}
    </div>
  );
}

function WeekReport({ venue, now }) {
  const end = new Date(now);
  end.setDate(end.getDate() + 7);
  const slots = venue.slots.filter(
    (s) => !s.closed && s.start > now && new Date(s.start) < end,
  );
  if (!slots.length)
    return <p>Ouvre des créneaux pour suivre tes sept prochains jours.</p>;
  const free = slots
    .filter((s) => !s.reserved)
    .sort((a, b) => a.start.localeCompare(b.start));
  const amount = free.reduce((n, s) => n + Number(s.price), 0);
  return (
    <section className="venue-week">
      <h3>Les 7 prochains jours</h3>
      <p>
        {slots.length - free.length} sur {slots.length} créneaux réservés.
      </p>
      <progress
        aria-label="Créneaux réservés sur sept jours"
        max={slots.length}
        value={slots.length - free.length}
      />
      {free.length ? (
        <>
          <p>
            Prochaine disponibilité le {dateTime(free[0].start)} ·{" "}
            {free[0].price} DT.
          </p>
          <small>
            Valeur des créneaux encore libres au tarif affiché : {amount} DT.
            Cette estimation exclut les règlements reçus.
          </small>
        </>
      ) : (
        <p>Tous les créneaux proposés sont réservés.</p>
      )}
    </section>
  );
}
