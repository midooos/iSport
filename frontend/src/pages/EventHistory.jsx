import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import Badge from "../components/Badge.jsx";
import Card from "../components/Card.jsx";
import { Pin } from "../components/HomeIllustrations.jsx";
import { useAuth } from "../context/useAuth.js";
import {
  fetchEventHistory,
  fetchUpcomingEvents,
} from "../services/eventApi.js";

function EventHistoryCard({ event, past }) {
  const date = new Date(event.startsAt);
  const time = date.toLocaleTimeString("fr-FR", {
    hour: "2-digit",
    minute: "2-digit",
  });

  return (
    <Card className="event">
      <div className="event__date">
        <span className="event__day">{date.getDate()}</span>
        <span className="event__month">
          {date.toLocaleDateString("fr-FR", { month: "short" })}
        </span>
      </div>

      <div className="event__body">
        <h2 className="event__title">
          <Link to={"/events/" + event.id}>{event.title}</Link>
        </h2>
        <p className="event__sport">{event.sport}</p>
        <p className="event__place">
          <Pin />
          <span>{event.place}, à {time}</span>
        </p>
      </div>

      <div className="event__status">
        <Badge variant={past ? "neutral" : "open"}>
          {past ? "Passé" : "À venir"}
        </Badge>
      </div>
    </Card>
  );
}

function EventSection({ title, events, past }) {
  return (
    <section className="event-history__section" aria-labelledby={past ? "past-events" : "upcoming-events"}>
      <h2 id={past ? "past-events" : "upcoming-events"}>{title}</h2>
      {events.length === 0 ? (
        <p className="event-history__empty">
          {past
            ? "Tu n'as encore participé à aucun événement passé."
            : "Tu n'es inscrit à aucun événement à venir."}
        </p>
      ) : (
        <ul className="event-list">
          {events.map((event) => (
            <li key={event.id}>
              <EventHistoryCard event={event} past={past} />
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

export default function EventHistory() {
  const { user,logout } = useAuth();
  const navigate = useNavigate();
  const [pastEvents, setPastEvents] = useState([]);
  const [upcomingEvents, setUpcomingEvents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState("");

  useEffect(() => {
    let ignore = false;

    Promise.all([
      fetchEventHistory(),
      fetchUpcomingEvents(),
    ]).then(([past, upcoming]) => {
      if (ignore) return;

      setPastEvents(past);
      setUpcomingEvents(upcoming.filter((event) => event.joinedByMe || event.organizerId===user.id));
    }).catch((error) => {
      if (ignore) return;

      if (error.status === 401) {
        logout();
        navigate("/login", {
          replace: true,
          state: { message: "Ta session a expiré. Reconnecte-toi." },
        });
        return;
      }
      setLoadError(error.message);
    }).finally(() => {
      if (!ignore) setLoading(false);
    });

    return () => {
      ignore = true;
    };
  }, [logout, navigate,user.id]);

  return (
    <div className="event-history-page">
      <header className="page__header">
        <h1>Historique de mes événements</h1>
        <p>Retrouve les événements passés et à venir que tu organises ou auxquels tu participes.</p>
      </header>

      {loading && <p role="status">Chargement de l'historique...</p>}
      {loadError && <p className="field__error" role="alert">{loadError}</p>}

      {!loading && !loadError && (
        <>
          <EventSection title="Événements à venir" events={upcomingEvents} />
          <EventSection title="Événements passés" events={pastEvents} past />
        </>
      )}
    </div>
  );
}
