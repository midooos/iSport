import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import Card from "../components/Card.jsx";
import Button from "../components/Button.jsx";
import { useAuth } from "../context/useAuth.js";
import {
    fetchEvent,
    fetchEventParticipants,
    joinEvent,
    leaveEvent
} from "../services/eventApi.js";

function formatDate(startsAt) {
    return new Date(startsAt).toLocaleDateString("fr-FR", {
        weekday: "long",
        day: "numeric",
        month: "long",
        year: "numeric"
    });
}

function formatTime(startsAt) {
    return new Date(startsAt).toLocaleTimeString("fr-FR", {
        hour: "2-digit",
        minute: "2-digit"
    });
}

function EventDetail() {
    const { id } = useParams();
    const navigate = useNavigate();
    const { user, logout } = useAuth();
    const [event, setEvent] = useState(null);
    const [participants, setParticipants] = useState([]);
    const [loadError, setLoadError] = useState("");
    const [actionError, setActionError] = useState("");
    const [pending, setPending] = useState(false);

    useEffect(function() {
        let ignore = false;

        async function load() {
            try {
                const [found, list] = await Promise.all([
                    fetchEvent(id),
                    fetchEventParticipants(id)
                ]);
                if (!ignore) {
                    setEvent(found);
                    setParticipants(list);
                }
            }
            catch (error) {
                if (ignore) {
                    return;
                }
                if (error.status === 401) {
                    logout();
                    navigate("/login", {
                        replace: true,
                        state: { message: "Ta session a expiré. Reconnecte-toi." }
                    });
                    return;
                }
                setLoadError(error.message);
            }
        }

        load();
        return function() {
            ignore = true;
        };
    }, [id, logout, navigate]);

    async function handleParticipation(action) {
        setActionError("");
        setPending(true);
        try {
            const updatedEvent = await action(Number(id));
            const updatedParticipants = await fetchEventParticipants(id);
            setEvent(updatedEvent);
            setParticipants(updatedParticipants);
        }
        catch (error) {
            if (error.status === 401) {
                logout();
                navigate("/login", {
                    replace: true,
                    state: { message: "Ta session a expiré. Reconnecte-toi." }
                });
                return;
            }
            setActionError(error.message);
        }
        finally {
            setPending(false);
        }
    }

    if (loadError !== "") {
        return <p className="field__error" role="alert">{loadError}</p>;
    }
    if (event === null) {
        return <p role="status">Chargement de l'événement...</p>;
    }

    const remaining = event.max - event.joined;
    const mapQuery = encodeURIComponent(event.place);

    return (
        <div className="event-detail">
            <header className="page__header event-detail__header">
                <p>{event.sport}</p>
                <h1>{event.title}</h1>
                <p>{formatDate(event.startsAt)} à {formatTime(event.startsAt)}</p>
            </header>

            <div className="event-detail__grid">
                <Card as="section" className="event-detail__summary">
                    <h2>Informations</h2>
                    <dl>
                        <div>
                            <dt>Lieu</dt>
                            <dd>{event.place}</dd>
                        </div>
                        <div>
                            <dt>Organisateur</dt>
                            <dd>{event.organizerLogin || "Non renseigné"}</dd>
                        </div>
                        <div>
                            <dt>Participants</dt>
                            <dd>{event.joined} / {event.max}</dd>
                        </div>
                        <div>
                            <dt>Places restantes</dt>
                            <dd>{remaining > 0 ? remaining : "Complet"}</dd>
                        </div>
                    </dl>

                    {actionError !== "" && (
                        <p className="field__error" role="alert">{actionError}</p>
                    )}

                    <div className="event-detail__actions">
                        {(event.organizerId === user.id || event.joinedByMe) && (
                            <Link
                                className="btn btn--secondary"
                                to={"/events/" + event.id + "/chat"}
                                state={{ eventTitle: event.title }}
                            >
                                Chat
                            </Link>
                        )}
                        {event.joinedByMe && (
                            <Button
                                variant="secondary"
                                disabled={pending}
                                onClick={() => handleParticipation(leaveEvent)}
                            >
                                {pending ? "En cours..." : "Quitter"}
                            </Button>
                        )}
                        {!event.joinedByMe && (
                            <Button
                                disabled={pending || remaining <= 0}
                                onClick={() => handleParticipation(joinEvent)}
                            >
                                {pending ? "En cours..." : "Rejoindre"}
                            </Button>
                        )}
                    </div>
                </Card>

                <Card as="section" className="event-detail__map">
                    <h2>Carte</h2>
                    <iframe
                        title={"Carte de " + event.place}
                        src={"https://www.google.com/maps?q=" + mapQuery + "&output=embed"}
                        loading="lazy"
                        referrerPolicy="no-referrer-when-downgrade"
                    />
                    <a
                        href={"https://www.google.com/maps/search/?api=1&query=" + mapQuery}
                        target="_blank"
                        rel="noreferrer"
                    >
                        Ouvrir dans Google Maps
                    </a>
                </Card>

                <Card as="section" className="event-detail__participants">
                    <h2>Participants ({participants.length})</h2>
                    {participants.length === 0 ? (
                        <p>Aucun participant pour le moment.</p>
                    ) : (
                        <ul>
                            {participants.map(participant => (
                                <li key={participant.id}>
                                    <span aria-hidden="true">●</span>
                                    {participant.login}
                                </li>
                            ))}
                        </ul>
                    )}
                </Card>
            </div>
        </div>
    );
}

export default EventDetail;
