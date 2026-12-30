import { useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../../context/useAuth.js";
import { getToken } from "../../services/api.js";
import { askAssistant } from "../../services/assistantApi.js";
import { joinEvent } from "../../services/eventApi.js";
import Results from "./Results.jsx";
import "./assistant.css";

function Icon({ name, size = 20 }) {
  const paths = {
    star: "M9.5 4.5C10.8 11.2 11.8 12.2 18.5 13.5C11.8 14.8 10.8 15.8 9.5 22.5C8.2 15.8 7.2 14.8 .5 13.5C7.2 12.2 8.2 11.2 9.5 4.5Z M18.6 .5C19.3 4.1 19.9 4.7 23.5 5.4C19.9 6.1 19.3 6.7 18.6 10.3C17.9 6.7 17.3 6.1 13.7 5.4C17.3 4.7 17.9 4.1 18.6 .5Z",
    send: "M12 20V4 M5 11l7-7 7 7",
    close: "M6 6l12 12M6 18L18 6",
    search: "M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0Zm-2 5 6 6",
    stats: "M5 20V10M12 20V4M19 20v-7",
    refresh: "M21 12a9 9 0 1 1-3-6.7L21 8M21 2v6h-6",
    reset: "M12 5H5a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-7M10 14l1-4 8-8 3 3-8 8-4 1Z",
  };
  return <svg aria-hidden="true" width={size} height={size} viewBox="0 0 24 24" fill="none"
    stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
    {name === "star" ? <path d={paths.star} fill="currentColor" stroke="none" /> : <path d={paths[name]} />}
  </svg>;
}

export default function AssistantChat() {
  const { logout } = useAuth();
  const navigate = useNavigate();
  const dialog = useRef(null);
  const launcher = useRef(null);
  const input = useRef(null);
  const latest = useRef(null);
  const active = useRef(null);
  const [session] = useState(getToken);
  const [open, setOpen] = useState(false);
  const [draft, setDraft] = useState("");
  const [history, setHistory] = useState([]);
  const [answer, setAnswer] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => () => active.current?.abort(), []);
  useEffect(() => {
    if (open) latest.current?.scrollIntoView({ block: "start" });
  }, [answer, busy, open, error]);

  function reset() {
    setHistory([]);
    setAnswer(null);
    setDraft("");
    setError("");
    setNotice("");
    input.current.focus();
  }

  async function ask(message, event = null) {
    if (!message || active.current || session !== getToken()) return;
    const controller = new AbortController();
    active.current = controller;
    const current = () => !controller.signal.aborted && session === getToken();
    const refresh = message === "Actualiser" && Boolean(answer?.context);
    const context = answer?.context;
    setError("");
    setNotice("");
    setBusy(true);
    if (!refresh) {
      setDraft("");
      setHistory(previous => [...previous.slice(-11), { message }]);
    }
    input.current.focus();
    try {
      if (event) {
        try {
          await joinEvent(event.id);
          if (!current()) return;
          setNotice("Inscription confirmée pour « " + event.title + " ».");
        } catch (err) {
          if (!current() || ![404, 409].includes(err.status)) throw err;
          setError(err.message);
        }
        window.dispatchEvent(new Event("isport:assistant-join"));
      }
      const previous = history.slice(-3).map(turn => turn.message).filter(Boolean);
      const response = await askAssistant(message, context, previous, controller.signal);
      if (!current()) return;
      setAnswer(response);
      setHistory(previous => [...previous.slice(0, -1), {
        message: previous.at(-1)?.message, reply: response.reply, engine: response.engine,
      }]);
    } catch (err) {
      if (!current()) return;
      if (err.status === 401) {
        logout();
        navigate("/login", { replace: true, state: { message: "Ta session a expiré. Reconnecte-toi." } });
        return;
      }
      setAnswer({ context });
      if (!refresh) setDraft(message);
      setError(err.message);
    } finally {
      if (current()) setBusy(false);
      active.current = null;
    }
  }

  function show() {
    dialog.current.showModal();
    setOpen(true);
    input.current.focus();
    if (answer?.events || answer?.activity) ask("Actualiser");
  }

  return (
    <>
      <button ref={launcher} className="coach-launch" aria-label="Ouvrir l’assistant iSport" aria-haspopup="dialog"
        aria-controls="coach" aria-expanded={open} hidden={open} onClick={show}>
        <Icon name="star" size={29} />
      </button>
      <dialog className="coach" id="coach" ref={dialog} aria-labelledby="coach-title"
        onClose={() => {
          setOpen(false);
          requestAnimationFrame(() => launcher.current?.focus({ preventScroll: true }));
        }}>
        <header className="coach-head">
          <span className="coach-logo"><Icon name="star" size={26} /></span>
          <h2 id="coach-title">Assistant iSport</h2>
          <button disabled={busy} onClick={reset} aria-label="Nouvelle conversation" title="Nouvelle conversation">
            <Icon name="reset" />
          </button>
          <button onClick={() => dialog.current.close()} aria-label="Fermer l’assistant"><Icon name="close" /></button>
        </header>

        <div className="coach-thread" role="log" aria-label="Conversation" aria-relevant="additions">
          <div className="coach-intro">
            <h3>On joue où ?</h3>
            <p>Dis-moi quel sport te tente, où et quand. Je peux aussi te montrer ton activité.</p>
            {!history.length && (
              <button className="coach-example" onClick={() => ask("Padel à Ariana après 18h")}>
                Padel à Ariana après 18h <span aria-hidden="true">↗</span>
              </button>
            )}
          </div>
          {history.map(({ message, reply, engine }, index) => (
            <div className="coach-turn" key={index} ref={index === history.length - 1 ? latest : null}>
              {message && <p dir="auto" className="coach-user" aria-label="Toi">{message}</p>}
              {index === history.length - 1 && notice && <p className="coach-success">{notice}</p>}
              {index === history.length - 1 && error && <p role="alert" className="coach-error">{error}</p>}
              {reply && <p dir="auto" className="coach-reply">{reply}
                <small> · {{ OLLAMA: "Ollama", GROK: "Grok", LOCAL: "Mode direct" }[engine]}</small>
              </p>}
            </div>
          ))}
          {busy && <p role="status" className="coach-note">Un instant…</p>}
          {!busy && answer && <Results response={answer} busy={busy} ask={ask}
            join={event => ask("Actualiser", event)} />}
          {!busy && answer?.context && <div className="coach-links">
            <button onClick={() => ask("Actualiser")}><Icon name="refresh" size={15} /> Actualiser</button>
            {answer.activity && <Link to="/assistant" onClick={() => dialog.current.close()}>Historique complet</Link>}
          </div>}
        </div>

        <div className="coach-tools">
          <div className="coach-actions">
            <button disabled={busy} onClick={() => ask("Trouver une rencontre")}>
              <Icon name="search" size={16} /> Trouver une rencontre
            </button>
            <button disabled={busy} onClick={() => ask("Mon activité")}>
              <Icon name="stats" size={16} /> Mon activité
            </button>
          </div>
          <form onSubmit={e => { e.preventDefault(); ask(draft.trim()); }}>
            <input ref={input} dir="auto" aria-label="Message à l’assistant" placeholder="Écris ton message…"
              maxLength={400} autoComplete="off" value={draft} onChange={e => setDraft(e.target.value)} />
            <button disabled={busy || !draft.trim()} aria-label="Envoyer"><Icon name="send" /></button>
          </form>
          <p className="coach-privacy">Les résultats et les statistiques viennent d’iSport.</p>
        </div>
      </dialog>
    </>
  );
}
