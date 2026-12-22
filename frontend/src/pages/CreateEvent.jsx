import { useState } from "react";
import { useNavigate } from "react-router-dom";
import EventForm from "../components/EventForm.jsx";
import { createEvent } from "../services/eventApi.js";
import { useAuth } from "../context/useAuth.js";

const EMPTY_VALUES = {
    title: "",
    sport: "",
    date: "",
    time: "",
    place: "",
    maxParticipants: ""
};

function CreateEvent() {
    const navigate = useNavigate();
    const { user, logout } = useAuth();
    const [error, setError] = useState("");
    const [loading, setLoading] = useState(false);

    async function handleSubmit(values) {
        setError("");
        setLoading(true);
        try {
            await createEvent(values);
            navigate("/", {
                state: {
                    message: "Événement créé avec succès !",
                    userId: user?.id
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
            setError(error.message);
        }
        finally {
            setLoading(false);
        }
    }

    return (
        <div className="create-event-page">
            <header className="page__header">
                <h1>Créer un événement</h1>
                <p>
                    Renseigne les informations pour inviter des joueurs.
                </p>
            </header>
            <EventForm
                initialValues={EMPTY_VALUES}
                onSubmit={handleSubmit}
                error={error}
                loading={loading}
                loadingLabel="Création en cours..."
                submitLabel="Créer l'événement"
            />
        </div>
    );
}

export default CreateEvent;
