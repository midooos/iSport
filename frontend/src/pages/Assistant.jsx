import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import Badge from "../components/Badge.jsx";
import Button from "../components/Button.jsx";
import Card from "../components/Card.jsx";
import { Pin } from "../components/HomeIllustrations.jsx";
import { useAuth } from "../context/useAuth.js";
import { getAssistantData } from "../services/assistantApi.js";
import { joinEvent } from "../services/eventApi.js";

function Breakdown({ title, counts, month = false }) {
  const entries = Object.entries(counts);
  if (!entries.length) return null;
  const max = Math.max(...Object.values(counts));
  return (
    <section>
      <h3>{title}</h3>
      <dl className="profile__details">
        {entries.map(([key, value]) => {
          const label = month
            ? new Date(key + "-01T12:00").toLocaleDateString("fr-FR", { month: "long", year: "numeric" })
            : key;
          return (
            <div className="profile__item" key={key}>
              <dt>{label}</dt>
              <dd><meter aria-label={label} min="0" max={max} value={value} /> {value}</dd>
            </div>
          );
        })}
      </dl>
    </section>
  );
}

function Activity({ stats }) {
  return (
    <Card className="profile">
      <h2 className="profile__title">Mon activité</h2>
      <dl className="profile__details">
        <div className="profile__item"><dt>Rejoints</dt><dd>{stats.joined}</dd></div>
        <div className="profile__item"><dt>Dont rencontres commencées</dt><dd>{stats.completed}</dd></div>
        <div className="profile__item"><dt>Créés</dt><dd>{stats.created}</dd></div>
      </dl>
      {stats.joined === 0 && <p>Tes graphiques apparaîtront après ta première inscription.</p>}
      <Breakdown title="Inscriptions par sport" counts={stats.bySport} />
      <Breakdown title="Inscriptions par mois de rencontre" counts={stats.byMonth} month />
    </Card>
  );
}

function Suggestion({ event, reason, pending, onJoin }) {
  const date = new Date(event.date + "T" + event.time);
  const places = event.maxParticipants - event.participantsCount;
  return (
    <Card className="event">
      <div className="event__date">
        <span className="event__day">{date.getDate()}</span>
        <span className="event__month">{date.toLocaleDateString("fr-FR", { month: "short" })}</span>
      </div>
      <div className="event__body">
        <h3 className="event__title">{event.title}</h3>
        <p className="event__sport">{event.sport}</p>
        <p className="event__place"><Pin /><span>{event.location}, à {event.time}</span></p>
        <p>{reason}</p>
      </div>
      <div className="event__status">
        <Badge variant="open">{places} {places > 1 ? "places restantes" : "place restante"}</Badge>
        <Button disabled={pending !== null} onClick={() => onJoin(event)}>
          {pending === event.id ? "En cours…" : "Rejoindre"}
        </Button>
      </div>
    </Card>
  );
}

export default function Assistant() {
  const navigate = useNavigate();
  const { logout } = useAuth();
  const [stats, setStats] = useState(null);
  const [items, setItems] = useState(null);
  const [pending, setPending] = useState(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [revision, setRevision] = useState(0);

  function refresh() {
    setError("");
    setItems(null);
    setRevision(value => value + 1);
  }

  useEffect(() => {
    window.addEventListener("isport:assistant-join", refresh);
    return () => window.removeEventListener("isport:assistant-join", refresh);
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    async function load(resource, update) {
      try {
        const data = await getAssistantData(resource, signal);
        if (!signal.aborted) update(data);
      } catch (err) {
        if (signal.aborted) return;
        if (err.status === 401) {
          logout();
          navigate("/login", { replace: true, state: { message: "Ta session a expiré. Reconnecte-toi." } });
        } else {
          setError(err.message);
        }
      }
    }
    load("analytics", setStats);
    load("recommendations", setItems);
    return () => controller.abort();
  }, [revision, logout, navigate]);

  async function join(event) {
    setPending(event.id);
    setNotice("");
    try {
      await joinEvent(event.id);
      setNotice(`Inscription confirmée pour « ${event.title} ».`);
      refresh();
    } catch (err) {
      if (err.status === 401) {
        logout();
        navigate("/login", { replace: true, state: { message: "Ta session a expiré. Reconnecte-toi." } });
      } else {
        if ([404, 409].includes(err.status)) refresh();
        setError(err.message);
      }
    } finally {
      setPending(null);
    }
  }

  return (
    <>
      <header className="page__header">
        <h1>Assistant IA</h1>
        <p>Tes prochaines rencontres et ton activité sportive.</p>
      </header>
      <div className="event-list">
        {notice && <p className="notice" role="status">{notice}</p>}
        {error && <div role="alert" className="action-error">
          <p>{error}</p>
          <Button variant="secondary" onClick={refresh} disabled={pending !== null}>Réessayer</Button>
        </div>}
        <h2>Suggestions pour toi</h2>
        {!items && !error && <p role="status">Recherche de rencontres…</p>}
        {items?.length === 0 && <p>Aucune autre rencontre disponible pour le moment.</p>}
        {items?.map(item => <Suggestion key={item.event.id} {...item} pending={pending} onJoin={join} />)}
        {stats && <Activity stats={stats} />}
      </div>
    </>
  );
}
