import { useEffect, useState } from "react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import Button from "../components/Button.jsx";
import Card from "../components/Card.jsx";
import { useAuth } from "../context/useAuth.js";
import { useNotifications } from "../context/useNotifications.js";
import {
    fetchEventMessages,
    postEventMessage
} from "../services/eventApi.js";

function formatSentAt(sentAt) {
    return new Date(sentAt).toLocaleString("fr-FR", {
        day: "numeric",
        month: "short",
        hour: "2-digit",
        minute: "2-digit"
    });
}

export default function EventChat() {
    const { id } = useParams();
    return <ChatThread key={id} id={id} />;
}

function ChatThread({ id }) {
    const location = useLocation();
    const navigate = useNavigate();
    const { user, logout } = useAuth();
    const { refresh: refreshNotifications } = useNotifications();
    const [messages, setMessages] = useState([]);
    const [draft, setDraft] = useState("");
    const [loading, setLoading] = useState(true);
    const [posting, setPosting] = useState(false);
    const [error, setError] = useState("");
    const [revision, setRevision] = useState(0);
    const eventTitle = location.state?.eventTitle || "Chat de l'événement";

    useEffect(function() {
        let ignore = false;

        async function load() {
            setLoading(true);
            setError("");

            try {
                const data = await fetchEventMessages(id);
                if (!ignore) {
                    setMessages(data);
                    refreshNotifications();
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
            finally {
                if (!ignore) {
                    setLoading(false);
                }
            }
        }

        load();
        return function() {
            ignore = true;
        };
    }, [id, revision, logout, navigate, location.key, refreshNotifications]);

    function refresh() {
        setRevision(value => value + 1);
    }

    async function handleSubmit(event) {
        event.preventDefault();
        const content = draft.trim();

        if (content === "") {
            setError("Saisis un message.");
            return;
        }
        if (content.length > 500) {
            setError("Le message ne doit pas dépasser 500 caractères.");
            return;
        }

        setPosting(true);
        setError("");

        try {
            const message = await postEventMessage(id, content);
            setMessages(current => [...current, message]);
            setDraft("");
        }
        catch (requestError) {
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
        finally {
            setPosting(false);
        }
    }

    return (
        <div className="chat-page">
            <header className="page__header chat__header">
                <div>
                    <p>Coordination du match</p>
                    <h1>{eventTitle}</h1>
                    <p>Échange avec les participants et l'organisateur.</p>
                </div>
                <Link className="btn btn--secondary" to="/">
                    Retour aux événements
                </Link>
            </header>

            <Card className="chat">
                <div className="chat__toolbar">
                    <h2>Messages</h2>
                    <Button
                        variant="secondary"
                        onClick={refresh}
                        disabled={loading || posting}
                    >
                        {loading ? "Actualisation..." : "Actualiser"}
                    </Button>
                </div>

                {error && (
                    <p className="field__error" role="alert">
                        {error}
                    </p>
                )}

                {loading && messages.length === 0 && (
                    <p role="status">Chargement des messages...</p>
                )}

                {!loading && messages.length === 0 && !error && (
                    <p className="chat__empty">
                        Aucun message pour le moment. Lance la conversation !
                    </p>
                )}

                {messages.length > 0 && (
                    <ol className="chat__messages" aria-live="polite">
                        {messages.map(message => {
                            const ownMessage = message.author.id === user.id;

                            return (
                                <li
                                    key={message.id}
                                    className={
                                        "chat__message"
                                        + (ownMessage ? " chat__message--mine" : "")
                                    }
                                >
                                    <div className="chat__message-meta">
                                        <strong>{ownMessage ? "Vous" : message.author.login}</strong>
                                        <time dateTime={message.sentAt}>
                                            {formatSentAt(message.sentAt)}
                                        </time>
                                    </div>
                                    <p>{message.content}</p>
                                </li>
                            );
                        })}
                    </ol>
                )}

                <form className="chat__composer" onSubmit={handleSubmit} noValidate>
                    <label htmlFor="chat-message">Votre message</label>
                    <textarea
                        id="chat-message"
                        name="message"
                        rows="3"
                        maxLength="500"
                        value={draft}
                        onChange={event => setDraft(event.target.value)}
                        placeholder="Écris un message..."
                    />
                    <div className="chat__composer-footer">
                        <span>{draft.length}/500</span>
                        <Button type="submit" disabled={posting || loading}>
                            {posting ? "Envoi..." : "Envoyer"}
                        </Button>
                    </div>
                </form>
            </Card>
        </div>
    );
}
