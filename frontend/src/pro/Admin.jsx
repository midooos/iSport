import { useRef, useState } from "react";
import { Panel, Tabs } from "./Common";
import { dateTime, usePanel } from "./usePanel";
import { call } from "./api";
import { useAuth } from "../context/useAuth";
const names = {
  confirmed: "Activé",
  pending: "En attente",
  active: "Validé",
  rejected: "Refusé",
  dismiss: "Classé",
  resolve: "Traité",
  open: "À traiter",
  hide: "Retiré",
  message: "Message",
  event: "Rencontre",
  venue: "Terrain",
  player: "Joueur",
};
function Dashboard() {
  const { data, status, act, busy, reload } = usePanel("admin");
  const [tab, set] = useState("Signalements"),
    [decision, ask] = useState(null),
    [query, search] = useState("");
  const dialog = useRef(null);
  if (!data) return status;
  const { people, metrics, reports, venues, orders, logs } = data;
  const button = (
    kind,
    id,
    action,
    label,
    subject,
    soft = false,
    quote = false,
  ) => (
    <button
      type="button"
      className={soft ? "soft" : ""}
      disabled={busy}
      onClick={() => {
        ask({ kind, id, action, label, subject, quote });
        dialog.current.showModal();
      }}
    >
      {label}
    </button>
  );
  function confirm(e) {
    e.preventDefault();
    const { kind, id, action } = decision,
      amount = Number(new FormData(e.currentTarget).get("amount"));
    dialog.current.close();
    act(
      () => call("admin", { kind, id, action, amount }),
      "Action enregistrée dans le journal.",
    );
  }
  return (
    <div className="pilot">
      <Panel
        title="Administration"
        eyebrow="iSport · Accès privé"
        picture="basket"
      >
        Supervise les joueurs, les terrains et les offres de la bêta.
      </Panel>
      <div className="pilot-metrics">
        <div>
          <b>{people.length}</b>Membres
        </div>
        <div>
          <b>{metrics.active}</b>Actifs sur 7 jours
        </div>
        <div>
          <b>{metrics.games}</b>Rencontres à venir
        </div>
        <div>
          <b>{metrics.bookings}</b>Réservations
        </div>
        <div>
          <b>{metrics.recorded} DT</b>Offres simulées
        </div>
      </div>
      <Tabs
        labels={["Signalements", "Comptes", "Terrains", "Offres", "Journal"]}
        value={tab}
        onChange={set}
      />
      <div className="action-feedback">{status}</div>
      <div className="pilot-box">
        <div className="pilot-actions">
          <h2>{tab}</h2>
          <button className="soft" onClick={reload}>
            Actualiser
          </button>
        </div>
        {tab === "Signalements" && (
          <>
            <p>{reports.filter((x) => x.status === "open").length} à traiter</p>
            {reports.map((f) => (
              <article className="admin-line" key={f.id}>
                <small>
                  {names[f.kind]} n° {f.target} · {names[f.status]} ·{" "}
                  {dateTime(f.day)}
                </small>
                <h3>
                  {f.reporter} signale {f.subjectName}
                </h3>
                <p>{f.reason}</p>
                <blockquote>{f.evidence}</blockquote>
                {f.status === "open" && (
                  <div className="pilot-actions">
                    {["message", "event"].includes(f.kind) &&
                      button(
                        "report",
                        f.id,
                        "hide",
                        "Retirer le contenu",
                        f.evidence,
                      )}
                    {button(
                      "report",
                      f.id,
                      "resolve",
                      "Marquer traité",
                      f.reason,
                      true,
                    )}
                    {button(
                      "report",
                      f.id,
                      "dismiss",
                      "Classer sans suite",
                      f.reason,
                      true,
                    )}
                  </div>
                )}
              </article>
            ))}
          </>
        )}
        {tab === "Comptes" && (
          <>
            <input
              aria-label="Pseudo"
              placeholder="Rechercher un pseudo"
              value={query}
              onChange={(e) => search(e.target.value)}
            />
            {people
              .filter((x) =>
                x.login.toLowerCase().includes(query.toLowerCase()),
              )
              .map((p) => (
                <article className="slot" key={p.id}>
                  <div>
                    <b>{p.login}</b>
                    <p>
                      {p.role === "admin"
                        ? "Administrateur"
                        : p.suspended
                          ? "Suspendu"
                          : "Actif"}{" "}
                      · n° {p.id}
                    </p>
                  </div>
                  {p.role !== "admin" &&
                    button(
                      "user",
                      p.id,
                      p.suspended ? "restore" : "suspend",
                      p.suspended ? "Réactiver" : "Suspendre",
                      p.login,
                      true,
                    )}
                </article>
              ))}
          </>
        )}
        {tab === "Terrains" && (
          <>
            {!venues.length && <p>Aucun terrain soumis.</p>}
            {venues.map((v) => (
              <article className="admin-line" key={v.id}>
                <small>
                  {names[v.status]} · {v.login} · {v.sport}
                </small>
                <h3>{v.name}</h3>
                <p>
                  {v.location} · {v.price} DT
                </p>
                <div className="pilot-actions">
                  {v.status !== "active" &&
                    button(
                      "venue",
                      v.id,
                      "active",
                      "Valider le terrain",
                      v.name,
                    )}
                  {v.status !== "rejected" &&
                    button(
                      "venue",
                      v.id,
                      "rejected",
                      v.status === "active" ? "Suspendre" : "Refuser",
                      v.name,
                      true,
                    )}
                </div>
              </article>
            ))}
          </>
        )}
        {tab === "Offres" && (
          <>
            <p>
              Simulation uniquement. Aucun paiement en ligne ni prélèvement
              automatique.
            </p>
            {orders.map((o) => (
              <article className="admin-line" key={o.id}>
                <small>
                  {o.day} · {names[o.status]}
                </small>
                <h3>
                  {o.name} · {o.product} ·{" "}
                  {o.amount ? o.amount + " DT" : "Sur devis"}
                </h3>
                <p>{o.label}</p>
                {o.status === "pending" && (
                  <div className="pilot-actions">
                    {button(
                      "order",
                      o.id,
                      "confirmed",
                      "Activer en test",
                      o.name + " · " + o.product,
                      false,
                      !o.amount,
                    )}
                    {button("order", o.id, "rejected", "Refuser", o.name, true)}
                  </div>
                )}
              </article>
            ))}
          </>
        )}
        {tab === "Journal" &&
          logs.map((l) => (
            <article className="slot" key={l.id}>
              <b>
                {l.login} · {l.action} n° {l.detail}
              </b>
              <time>{dateTime(l.at)}</time>
            </article>
          ))}
      </div>
      <dialog className="pilot-dialog" ref={dialog} aria-label="Confirmation">
        {decision && (
          <form onSubmit={confirm} key={decision.action + decision.id}>
            <h2>{decision.label} ?</h2>
            <p>{decision.subject}</p>
            {decision.quote && (
              <label>
                Montant simulé (DT)
                <input
                  type="number"
                  name="amount"
                  min={1}
                  max={5000}
                  required
                />
              </label>
            )}
            <div className="pilot-actions">
              <button>Confirmer</button>
              <button
                type="button"
                className="soft"
                onClick={() => dialog.current.close()}
              >
                Annuler
              </button>
            </div>
          </form>
        )}
      </dialog>
    </div>
  );
}
export default function Admin() {
  const { user, updateUser } = useAuth();
  const [error, fail] = useState("");
  async function claim(e) {
    e.preventDefault();
    const form = e.currentTarget,
      code = new FormData(form).get("code");
    form.reset();
    try {
      updateUser({ ...user, ...(await call("admin/claim", { code })) });
    } catch {
      fail("Accès réservé à la personne responsable de la plateforme.");
    }
  }
  if (user.role === "admin") return <Dashboard />;
  return (
    <div className="pilot pilot-box pilot-claim">
      <h1>Espace réservé</h1>
      <p>
        Activation unique de l’administrateur sur le compte <b>{user.login}</b>.
      </p>
      <form onSubmit={claim}>
        <label>
          Code d’activation privé
          <input required type="password" name="code" autoComplete="off" />
        </label>
        {error && <p role="alert">{error}</p>}
        <button>Activer l’administration</button>
      </form>
    </div>
  );
}
