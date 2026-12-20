import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import Badge from "../components/Badge.jsx";
import Card from "../components/Card.jsx";
import { useAuth } from "../context/useAuth.js";
import { fetchMyEvents } from "../services/eventApi.js";

function roleLabel(event, userId) {
    const organized = event.organizerId === userId;

    if (organized && event.joinedByMe) {
        return "Organisateur & participant";
    }
    if (organized) {
        return "Organisateur";
    }
    return "Participant";
}

function EventCard({ event, past, userId }) {
    const date = new Date(event.startsAt);
    const time = date.toLocaleTimeString("fr-FR", {
        hour: "2-digit",
        minute: "2-digit"
    });

    return (
        <Card className="event history__event">
            <div className="event__date">
                <span className="event__day">{date.getDate()}</span>
                <span className="event__month">
                    {date.toLocaleDateString("fr-FR", { month: "short" })}
                </span>
            </div>

            <div className="event__body">
                <h3 className="event__title">{event.title}</h3>
                <p className="event__sport">{event.sport}</p>
                <p className="event__place">
                    {event.place}, à {time}
                </p>
                <p className="history__participants">
                    {event.joined} / {event.max} participants
                </p>
            </div>

            <div className="event__status">
                <Badge variant={past ? "neutral" : "open"}>
                    {past ? "Passé" : "À venir"}
                </Badge>
                <Badge variant="neutral">{roleLabel(event, userId)}</Badge>
            </div>
        </Card>
    );
}

function EventSection({ title, events, past, userId }) {
    return (
        <section className="history__section" aria-labelledby={past ? "past-title" : "upcoming-title"}>
            <h2 id={past ? "past-title" : "upcoming-title"}>
                {title} ({events.length})
            </h2>
            {events.length === 0 ? (
                <p className="history__empty">Aucun événement dans cette liste.</p>
            ) : (
                <ul className="event-list">
                    {events.map(event => (
                        <li key={event.id}>
                            <EventCard event={event} past={past} userId={userId} />
                        </li>
                    ))}
                </ul>
            )}
        </section>
    );
}

export default function MyEvents() {
    const navigate = useNavigate();
    const { user, logout } = useAuth();
    const [history, setHistory] = useState(null);
    const [error, setError] = useState("");

    useEffect(function() {
        let ignore = false;

        async function load() {
            try {
                const data = await fetchMyEvents();
                if (!ignore) {
                    setHistory(data);
                }
            }
            catch (requestError) {
                if (ignore) {
                    return;
                }
                if (requestError.status === 401) {
                    logout();
                    navigate("/login", {
                        replace: true,
                        state: { message: "Ta session a expiré. Reconnecte-toi." }
                    });
                    return;
                }
                setError(requestError.message);
            }
        }

        load();
        return function() {
            ignore = true;
        };
    }, [logout, navigate]);

    return (
        <>
            <header className="page__header">
                <h1>Mon historique</h1>
                <p>Retrouve les événements que tu as créés ou auxquels tu as participé.</p>
            </header>

            {error && <p className="field__error" role="alert">{error}</p>}
            {!history && !error && <p role="status">Chargement de ton historique...</p>}

            {history && (
                <>
                    <EventSection
                        title="À venir"
                        events={history.upcoming}
                        userId={user.id}
                    />
                    <EventSection
                        title="Passés"
                        events={history.past}
                        past
                        userId={user.id}
                    />
                    <Link className="btn btn--secondary history__back" to="/profile">
                        Retour au profil
                    </Link>
                </>
            )}
        </>
    );
}
