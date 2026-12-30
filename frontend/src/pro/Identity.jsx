import { useEffect, useRef, useState } from "react";
import { useNavigate, useLocation } from "react-router-dom";
import { useAuth } from "../context/useAuth";
import { call } from "./api";
import "./identity.css";

let sdk;
function loadGoogle() {
  if (window.google?.accounts?.id)
    return Promise.resolve(window.google.accounts.id);
  if (!sdk) {
    sdk = new Promise((resolve, reject) => {
      const script = document.createElement("script");
      script.src = "https://accounts.google.com/gsi/client?hl=fr";
      script.async = true;
      script.onload = () => resolve(window.google.accounts.id);
      script.onerror = () => {
        sdk = null;
        reject(new Error("Le bouton Google n’a pas pu se charger."));
      };
      document.head.appendChild(script);
    });
  }
  return sdk;
}

export function GoogleButton({ onLinked, options, firstPassword }) {
  const { openSession } = useAuth();
  const navigate = useNavigate();
  const next = useLocation().state?.next;
  const target = useRef(null);
  const [error, fail] = useState("");
  const [round, repeat] = useState(0);
  const [pending, wait] = useState(false);
  const client = options?.googleClientId;

  useEffect(() => {
    if (!client) return;
    const node = target.current;
    let active = true;
    async function setup() {
      try {
        const google = await loadGoogle();
        if (!active) return;
        const { nonce } = await call("auth/google/challenge", {});
        if (!active) return;
        google.initialize({
          client_id: client,
          nonce,
          auto_select: false,
          callback: async ({ credential }) => {
            if (!active) return;
            wait(true);
            fail("");
            try {
              const url = firstPassword
                ? "identity/google/password"
                : onLinked
                  ? "identity/google"
                  : "auth/google";
              const data = await call(url, {
                nonce,
                credential,
                ...firstPassword,
              });
              if (!active) return;
              if (onLinked) onLinked(data);
              else {
                openSession(data);
                navigate(
                  typeof next === "string" &&
                    /^\/(?:events\/\d+|admin|venues|players|profile)(?:\/chat)?$/.test(
                      next,
                    )
                    ? next
                    : "/",
                  { replace: true },
                );
              }
            } catch (e) {
              if (active) {
                fail(e.message);
                repeat((n) => n + 1);
              }
            } finally {
              if (active) wait(false);
            }
          },
        });
        google.renderButton(node, {
          theme: "outline",
          size: "large",
          text: "continue_with",
          shape: "pill",
          locale: "fr",
          width: Math.min(360, Math.max(200, Math.floor(node.clientWidth))),
        });
      } catch (e) {
        if (active) fail(e.message);
      }
    }
    setup();
    return () => {
      active = false;
      node.replaceChildren();
    };
  }, [client, onLinked, openSession, next, navigate, round, firstPassword]);

  if (!client) return null;
  return (
    <div className="id-google">
      {firstPassword ? (
        <h3>Confirme avec Google pour enregistrer</h3>
      ) : onLinked ? (
        <h3>Lier mon compte Google</h3>
      ) : (
        <span className="id-or">ou</span>
      )}
      <div className="id-google-target" ref={target} aria-busy={pending} />
      {pending && <p role="status">Vérification en cours…</p>}
      {error && (
        <p className="field__error" role="alert">
          {error}
        </p>
      )}
      <small>
        {onLinked
          ? "Choisis la même adresse que ton compte iSport."
          : "À la première connexion, Google peut créer ton compte iSport. Déjà inscrit ? Lie Google depuis ton profil."}{" "}
        Seuls ton identifiant Google et ton adresse servent à la connexion.{" "}
        <a href="/confidentialite.html" target="_blank" rel="noreferrer">
          Confidentialité
        </a>
      </small>
    </div>
  );
}

function FirstPassword({ update, options }) {
  const [values, set] = useState(null);
  const [error, fail] = useState("");
  function prepare(e) {
    e.preventDefault();
    const { password, confirmation } = Object.fromEntries(
      new FormData(e.currentTarget),
    );
    if (password !== confirmation)
      return fail("Les mots de passe ne correspondent pas.");
    if (
      !password.trim() ||
      password.length < 8 ||
      new TextEncoder().encode(password).length > 72
    )
      return fail(
        "Choisis au moins 8 caractères, dans la limite de 72 octets.",
      );
    set({ password, confirmation });
  }
  return (
    <details>
      <summary>Créer un mot de passe pour l’application mobile</summary>
      <p>
        Utilise ensuite ton adresse et ce mot de passe sur mobile. Google
        restera disponible sur le site.
      </p>
      {values ? (
        <>
          <GoogleButton
            options={options}
            onLinked={update}
            firstPassword={values}
          />
          <button className="id-link" type="button" onClick={() => set(null)}>
            Annuler
          </button>
        </>
      ) : (
        <form onSubmit={prepare} className="id-pass">
          <label>
            Mot de passe
            <input
              type="password"
              name="password"
              required
              minLength={8}
              autoComplete="new-password"
            />
          </label>
          <label>
            Confirmation
            <input
              type="password"
              name="confirmation"
              required
              autoComplete="new-password"
            />
          </label>
          {error && (
            <p role="alert" className="field__error">
              {error}
            </p>
          )}
          <button type="submit" className="btn btn--primary">
            Continuer
          </button>
        </form>
      )}
    </details>
  );
}

export function Verification({ email, state, update, options }) {
  const [code, setCode] = useState("");
  const [remaining, tick] = useState(0);
  const [message, show] = useState("");
  const [error, fail] = useState("");
  const [busy, lock] = useState(false);
  const [sent, setSent] = useState(false);
  useEffect(() => {
    if (remaining <= 0) return;
    const t = setTimeout(() => tick((n) => n - 1), 1000);
    return () => clearTimeout(t);
  }, [remaining]);
  async function run(action) {
    lock(true);
    fail("");
    show("");
    try {
      if (action === "send") {
        const reply = await call("identity/email/send", {});
        tick(reply.retryIn);
        setSent(true);
        setCode("");
        show(
          "Code envoyé. Il reste valable dix minutes. Pense aussi aux indésirables.",
        );
      } else {
        update(await call("identity/email/verify", { code }));
        show("Adresse vérifiée.");
      }
    } catch (e) {
      fail(e.message);
    } finally {
      lock(false);
    }
  }
  if (
    !state ||
    !options ||
    (!options.emailCodes &&
      !options.googleClientId &&
      !state.googleLinked &&
      !state.emailVerified)
  )
    return null;
  return (
    <section className="id-card">
      <h3>
        {state.emailVerified
          ? "Adresse vérifiée"
          : options.emailCodes
            ? "Confirme ton adresse"
            : "Adresse de connexion"}
      </h3>
      <p>{email}</p>
      {!state.emailVerified && options.emailCodes && (
        <>
          <button
            className="btn btn--secondary"
            disabled={busy || remaining > 0}
            onClick={() => run("send")}
          >
            {remaining
              ? "Nouvel envoi dans " + remaining + " s"
              : sent
                ? "Renvoyer un code"
                : "Envoyer un code par e-mail"}
          </button>
          {sent || (
            <button className="id-link" onClick={() => setSent(true)}>
              J’ai déjà un code
            </button>
          )}
          {sent && (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                run("verify");
              }}
            >
              <label htmlFor="verify-code">Code à six chiffres</label>
              <input
                id="verify-code"
                autoComplete="one-time-code"
                required
                pattern="[0-9]{6}"
                inputMode="numeric"
                maxLength={6}
                value={code}
                onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
              />
              <button
                className="btn btn--primary"
                disabled={busy || code.length !== 6}
              >
                Confirmer
              </button>
            </form>
          )}
        </>
      )}
      {message && <p role="status">{message}</p>}
      {error && (
        <p role="alert" className="field__error">
          {error}
        </p>
      )}
      {state.googleOnly && options.googleClientId && (
        <FirstPassword
          options={options}
          update={(value) => {
            update(value);
            show(
              "Mot de passe enregistré. Tu peux maintenant l’utiliser sur mobile.",
            );
          }}
        />
      )}
      {state.googleLinked ? (
        <p>
          Google est lié à cette adresse.
          {state.googleOnly
            ? " Utilise le bouton Google pour te connecter sur le site."
            : " Tu peux aussi utiliser ton mot de passe."}
        </p>
      ) : (
        <GoogleButton onLinked={update} options={options} />
      )}
    </section>
  );
}
