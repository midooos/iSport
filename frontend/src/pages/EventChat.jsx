import PlayerName from "../pro/PlayerName";
import { Report } from "../pro/Common";
import { call, live } from "../pro/api";
import { useEffect, useState, useRef } from "react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import Button from "../components/Button.jsx";
import Card from "../components/Card.jsx";
import { useAuth } from "../context/useAuth.js";
import { useNotifications } from "../context/useNotifications.js";
import {
  fetchEvent,
  fetchEventMessages,
  postEventMessage,
} from "../services/eventApi.js";

function formatSentAt(sentAt) {
  return new Date(sentAt).toLocaleString("fr-FR", {
    day: "numeric",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
  });
}

export default function EventChat() {
  const { id } = useParams();
  return <ChatThread key={id} id={id} />;
}

// Keep only this thread's small, authorized portraits in memory. Most refreshes
// contain the same authors, even when there are hundreds of messages.
function usePortraits(messages, viewer) {
  const authors = [
    ...new Set(messages.map((m) => m.author.id).filter((id) => id !== viewer)),
  ]
    .sort((a, b) => a - b)
    .join(",");
  const [photos, setPhotos] = useState({});
  const revision = useRef(0);
  useEffect(() => {
    if (!authors) return;
    let generation = 0;
    const ids = authors.split(",").map(Number);
    async function reload() {
      const current = ++generation;
      const version = revision.current;
      if (document.hidden) return;
      const next = {};
      for (let i = 0; i < ids.length; i += 12) {
        try {
          const batch = await call("players/portraits", ids.slice(i, i + 12));
          Object.assign(next, batch);
        } catch {
          // Initials keep the thread usable on a slow network.
        }
        if (generation !== current || version !== revision.current) return;
      }
      setPhotos(next);
    }
    reload();
    const timer = setInterval(reload, 60000);
    document.addEventListener("visibilitychange", reload);
    return () => {
      generation++;
      clearInterval(timer);
      document.removeEventListener("visibilitychange", reload);
    };
  }, [authors, viewer]);
  return [
    photos,
    (id, photo) => {
      revision.current++;
      setPhotos((old) => ({ ...old, [id]: photo }));
    },
  ];
}

function ChatThread({ id }) {
  const location = useLocation();
  const navigate = useNavigate();
  const { user, logout } = useAuth();
  const { connected, refresh: refreshNotifications } = useNotifications();
  const [messages, setMessages] = useState([]);
  const [portraits, updatePortrait] = usePortraits(messages, user.id);
  const [draft, setDraft] = useState("");
  const [loading, setLoading] = useState(true);
  const [posting, setPosting] = useState(false);
  const [error, setError] = useState("");
  const [revision, setRevision] = useState(0);
  const [eventTitle, setTitle] = useState(
    location.state?.eventTitle || "Discussion",
  );
  useEffect(() => {
    let present = true;
    fetchEvent(id)
      .then((e) => {
        if (present) setTitle(e.title);
      })
      .catch(() => {});
    return () => {
      present = false;
    };
  }, [id]);

  const list = useRef(null);
  const bottom = useRef(true);

  const sending = useRef(false);
  useEffect(
    () =>
      live((e) => {
        if (e.kind === "connected" || e.kind === "chat") {
          if (!e.gid || e.gid === Number(id)) setRevision((x) => x + 1);
        }
      }),
    [id],
  );
  useEffect(() => {
    const el = list.current;
    if (el && bottom.current) el.scrollTop = el.scrollHeight;
  }, [messages]);
  useEffect(
    function () {
      let ignore = false;

      async function load() {
        if (document.hidden || sending.current) return;
        setError("");

        try {
          const data = await fetchEventMessages(id);
          if (!ignore) {
            if (sending.current) return;
            setMessages(data);
            refreshNotifications();
          }
        } catch (requestError) {
          if (ignore) {
            return;
          }
          if (requestError.status === 401) {
            logout();
            navigate("/login", {
              replace: true,
              state: { message: "Ta session a expiré. Reconnecte-toi." },
            });
            return;
          }
          if ([403, 404].includes(requestError.status)) setMessages([]);
          setError(requestError.message);
        } finally {
          if (!ignore) {
            setLoading(false);
          }
        }
      }

      load();
      const timer = setInterval(load, connected ? 60000 : 4500);
      document.addEventListener("visibilitychange", load);
      return function () {
        clearInterval(timer);
        document.removeEventListener("visibilitychange", load);
        ignore = true;
      };
    },
    [
      id,
      connected,
      revision,
      logout,
      navigate,
      location.key,
      refreshNotifications,
    ],
  );

  function refresh() {
    setRevision((value) => value + 1);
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

    sending.current = true;
    setPosting(true);
    setError("");

    try {
      const message = await postEventMessage(id, content);
      bottom.current = true;
      setMessages((current) =>
        current.some((m) => m.id === message.id)
          ? current
          : [...current, message],
      );
      setDraft("");
    } catch (requestError) {
      if (requestError.status === 401) {
        logout();
        navigate("/login", {
          replace: true,
          state: { message: "Ta session a expiré. Reconnecte-toi." },
        });
        return;
      }
      setError(requestError.message);
    } finally {
      sending.current = false;
      refresh();
      setPosting(false);
    }
  }

  return (
    <div className="chat-page">
      <header className="page__header chat__header">
        <div>
          <p>Discussion privée de la rencontre</p>
          <h1>{eventTitle}</h1>
        </div>
        <Link className="btn btn--secondary" to="/">
          Retour
        </Link>
      </header>

      <Card className="chat">
        <div className="chat__toolbar">
          <h2>Messages</h2>
          <span className="pilot-live">
            {connected ? "En direct" : "Mise à jour automatique"}
          </span>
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
          <ol
            ref={list}
            onScroll={(e) => {
              const l = e.currentTarget;
              bottom.current =
                l.scrollHeight - l.scrollTop - l.clientHeight < 70;
            }}
            className="chat__messages"
            aria-live="polite"
          >
            {messages.map((message) => {
              const ownMessage = message.author.id === user.id;

              return (
                <li
                  key={message.id}
                  className={
                    "chat__message" + (ownMessage ? " chat__message--mine" : "")
                  }
                >
                  <div className="chat__message-meta">
                    <PlayerName
                      id={message.author.id}
                      login={message.author.login}
                      mine={ownMessage}
                      portrait={portraits[message.author.id]}
                      onPortrait={updatePortrait}
                    />
                    <time dateTime={message.sentAt}>
                      {formatSentAt(message.sentAt)}
                    </time>
                  </div>
                  <p>{message.content}</p>
                  {!ownMessage && <Report kind="message" id={message.id} />}
                </li>
              );
            })}
          </ol>
        )}

        <form className="chat__composer" onSubmit={handleSubmit} noValidate>
          <textarea
            id="chat-message"
            aria-label="Votre message"
            name="message"
            rows="2"
            disabled={posting}
            onKeyDown={(e) => {
              if (
                !e.shiftKey &&
                !e.nativeEvent.isComposing &&
                e.key === "Enter" &&
                draft.trim()
              ) {
                e.preventDefault();
                e.currentTarget.form.requestSubmit();
              }
            }}
            maxLength="500"
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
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
