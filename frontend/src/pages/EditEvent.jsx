import { useEffect, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import EventForm from "../components/EventForm.jsx";
import Button from "../components/Button.jsx";
import { useAuth } from "../context/useAuth.js";
import {
    cancelEvent,
    fetchUpcomingEvents,
    updateEvent
} from "../services/eventApi.js";

function EditEvent() {
    const { id } = useParams();
    const navigate = useNavigate();
    const { user, logout } = useAuth();
    const [event, setEvent] = useState(null);
    const [loadError, setLoadError] = useState("");
    const [actionError, setActionError] = useState("");
    const [loading, setLoading] = useState(false);
    const [cancelLoading, setCancelLoading] = useState(false);

    useEffect(function() {
        let ignore = false;

        async function loadEvent() {
            try {
                const events = await fetchUpcomingEvents();
                const found = events.find(item => item.id === Number(id));
                if (ignore) {
                    return;
                }
                if (!found) {
                    setLoadError("Événement introuvable.");
                    return;
                }
                if (found.organizerId !== user.id) {
                    setLoadError("Seul l'organisateur peut modifier cet événement.");
                    return;
                }
                setEvent(found);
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

        loadEvent();
        return function() {
            ignore = true;
        };
    }, [id, logout, navigate, user.id]);

    async function handleSubmit(values) {
        setActionError("");
        setLoading(true);
        try {
            await updateEvent(Number(id), values);
            navigate("/", {
                state: {
                    message: "Événement modifié avec succès !",
                    userId: user.id
                }
            });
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
            setLoading(false);
        }
    }

    async function handleCancel() {
        if (!window.confirm("Annuler cet événement ? Cette action est définitive.")) {
            return;
        }

        setActionError("");
        setCancelLoading(true);
        try {
            await cancelEvent(Number(id));
            navigate("/", {
                state: {
                    message: "Événement annulé avec succès !",
                    userId: user.id
                }
            });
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
            setCancelLoading(false);
        }
    }

    if (loadError !== "") {
        return <p className="field__error" role="alert">{loadError}</p>;
    }

    if (event === null) {
        return <p role="status">Chargement de l'événement...</p>;
    }

    const startsAt = event.startsAt.split("T");

    return (
        <div className="create-event-page">
            <header className="page__header">
                <h1>Modifier l'événement</h1>
                <p>Mets à jour les informations visibles par les joueurs.</p>
            </header>

            <EventForm
                initialValues={{
                    title: event.title,
                    sport: event.sport,
                    date: startsAt[0],
                    time: startsAt[1],
                    place: event.place,
                    maxParticipants: String(event.max)
                }}
                onSubmit={handleSubmit}
                error={actionError}
                loading={loading}
                disabled={cancelLoading}
                loadingLabel="Modification en cours..."
                submitLabel="Enregistrer les modifications"
            >
                <Button
                    variant="secondary"
                    onClick={handleCancel}
                    disabled={cancelLoading || loading}
                >
                    {cancelLoading ? "Annulation en cours..." : "Annuler l'événement"}
                </Button>
            </EventForm>
        </div>
    );
}

export default EditEvent;
