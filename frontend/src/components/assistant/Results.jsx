const periods = { TODAY: "Aujourd’hui", WEEK: "Cette semaine", MONTH: "Ce mois" };
const dates = { ...periods, TOMORROW: "Demain", WEEKEND: "Ce week-end" };

function formatDate(date, options = { day: "numeric", month: "short", year: "numeric" }) {
  return new Date(date + "T12:00").toLocaleDateString("fr-FR", options);
}

function Totals({ title, counts }) {
  return (
    <section className="coach-totals">
      <h4>{title}</h4>
      <strong>{counts.total}</strong>
      <span>{counts.started} déjà commencé{counts.started === 1 ? "" : "s"}</span>
      <span>{counts.upcoming} à venir</span>
    </section>
  );
}

function Activity({ activity, period, busy, ask }) {
  const { firstDay, lastDay, registered, organized } = activity;
  return (
    <div className="coach-stats">
      <div className="coach-periods" role="group" aria-label="Période">
        {Object.entries(periods).map(([id, label]) => (
          <button key={id} disabled={busy} aria-pressed={period === id}
            onClick={() => ask("Mon activité " + label.toLowerCase())}>{label}</button>
        ))}
      </div>
      <p className="coach-range">{formatDate(firstDay)}{firstDay !== lastDay && " – " + formatDate(lastDay)}</p>
      <div className="coach-columns">
        <Totals title="Mes inscriptions" counts={registered} />
        <Totals title="J’organise" counts={organized} />
      </div>
      <p className="coach-note">Une inscription ne confirme pas ta présence. Une rencontre peut compter dans les deux colonnes.</p>
      {(registered.total > 0 || organized.total > 0) && (
        <details>
          <summary>Répartition par sport</summary>
          {[[registered, "Mes inscriptions"], [organized, "Mes organisations"]].map(([counts, label]) =>
            counts.total > 0 && <div key={label}>
              <b>{label}</b>
              {Object.entries(counts.bySport).map(([sport, count]) => (
                <div className="coach-sport" key={sport}>
                  <span>{sport}</span><meter aria-label={sport} min="0" max={counts.total} value={count} /> {count}
                </div>
              ))}
            </div>
          )}
        </details>
      )}
    </div>
  );
}

function Match({ item: { event, reason }, busy, join }) {
  const remaining = event.maxParticipants - event.participantsCount;
  return (
    <article className="coach-match">
      <div className="coach-meta">
        <b>{event.sport}</b>
        <span>{remaining} place{remaining > 1 ? "s" : ""}</span>
      </div>
      <h4>{event.title}</h4>
      <time dateTime={event.date + "T" + event.time}>
        {formatDate(event.date, { weekday: "short", day: "numeric", month: "short" })} · {event.time}
      </time>
      <p>{event.location}</p>
      <p className="coach-why">{reason}</p>
      <div className="coach-bottom">
        <details>
          <summary>Détails</summary>
          <p>{event.participantsCount} sur {event.maxParticipants} inscrits</p>
          {event.organizer && <p>Par {event.organizer.login}</p>}
        </details>
        <button className="coach-join" disabled={busy} onClick={() => join(event)}
          aria-label={"Rejoindre " + event.title}>Rejoindre</button>
      </div>
    </article>
  );
}

export default function Results({ response, busy, ask, join }) {
  const { events, activity, context } = response;
  if (activity) return <Activity activity={activity} period={context.period} busy={busy} ask={ask} />;
  if (!events) return null;
  const { sport, location, period, fromTime, beforeTime } = context;
  const filters = [sport, location, dates[period], fromTime && "dès " + fromTime.slice(0, 5),
    beforeTime && "avant " + beforeTime.slice(0, 5)].filter(Boolean);
  return (
    <>
      {filters.length > 0 && <p className="coach-filters">{filters.join(" · ")}</p>}
      {events.map(item => <Match key={item.event.id} item={item} busy={busy} join={join} />)}
      {filters.length > 0 && (
        <button className="coach-clear" disabled={busy} onClick={() => ask("Nouvelle recherche")}>
          Voir tous les sports et créneaux
        </button>
      )}
    </>
  );
}
