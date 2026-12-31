import { GoogleButton } from "../pro/Identity";
import { useOptions } from "../pro/useIdentity";
import { call } from "../pro/api";
import "../pro/discover.css";
import { useState, useEffect } from "react";
import { Link, useNavigate } from "react-router-dom";
import Input from "../components/Input.jsx";
import Button from "../components/Button.jsx";
import { register } from "../services/api.js";
import { validateRegister } from "../utils/validation.js";

const EMPTY = { login: "", email: "", password: "", confirmPassword: "" };

function ConfirmLink({ proof }) {
  const navigate = useNavigate();
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    // Keep the one-time proof in memory only, never in browser history or analytics.
    window.history.replaceState(window.history.state, "", "/register");
  }, []);
  async function confirm(event) {
    event.preventDefault();
    if (busy || !password) return;
    setBusy(true);
    setError("");
    try {
      await call("auth/register/confirm", { proof, password });
      navigate("/login", {
        replace: true,
        state: {
          message:
            "Adresse vérifiée. Connecte-toi ici ou dans l’application iSport.",
        },
      });
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  }
  return (
    <section className="auth-page" aria-labelledby="finish-title">
      <header className="page__header auth-page__header">
        <h1 id="finish-title">Finalise ton inscription</h1>
        <p>
          Confirme le mot de passe choisi sur iSport. Si tu n’as pas demandé
          cette inscription, ferme la page.
        </p>
      </header>
      <form className="form" onSubmit={confirm}>
        <Input
          label="Mot de passe iSport"
          type="password"
          id="signup-password"
          name="password"
          autoComplete="current-password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
        />
        {error && (
          <p className="field__error" role="alert">
            {error}
          </p>
        )}
        <Button type="submit" disabled={busy || !password}>
          {busy ? "Vérification…" : "Confirmer et créer mon compte"}
        </Button>
        <a className="match-text" href="/register">
          Recommencer l’inscription
        </a>
      </form>
    </section>
  );
}

export default function Register() {
  const [proof] = useState(() =>
    new URLSearchParams(window.location.hash.slice(1)).get("confirm"),
  );
  return proof ? <ConfirmLink proof={proof} /> : <Signup />;
}

function Signup() {
  const navigate = useNavigate();
  const [pending, setPending] = useState(null);
  const [pin, setPin] = useState("");
  const [retry, setRetry] = useState(0);
  useEffect(() => {
    if (!pending) return;
    const id = setInterval(() => setRetry((t) => Math.max(0, t - 1)), 1000);
    return () => clearInterval(id);
  }, [pending]);
  function finish() {
    navigate("/login", {
      replace: true,
      state: {
        message: pending
          ? "Adresse vérifiée. Connecte-toi pour continuer."
          : "Compte créé. Tu peux te connecter.",
      },
    });
  }
  async function verify(event) {
    event.preventDefault();
    if (loading || pin.length !== 6) return;
    setServerError("");
    setLoading(true);
    try {
      await call("auth/register/verify", {
        challenge: pending.challenge,
        code: pin,
      });
      finish();
    } catch (e) {
      setServerError(e.message);
    } finally {
      setLoading(false);
    }
  }
  const options = useOptions();
  const [values, setValues] = useState(EMPTY);
  const [errors, setErrors] = useState({});
  const [serverError, setServerError] = useState("");
  const [loading, setLoading] = useState(false);

  const handleChange = (event) => {
    const { name, value } = event.target;
    setValues((current) => ({ ...current, [name]: value }));
    // l'erreur d'un champ disparaît dès qu'on le modifie
    setErrors((current) => ({ ...current, [name]: undefined }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setServerError("");

    if (loading || (pending && retry)) return;
    const found = validateRegister(values);
    setErrors(found);
    if (Object.keys(found).length > 0) return;

    setLoading(true);
    try {
      const result = await register({
        login: values.login.trim(),
        email: values.email.trim(),
        password: values.password,
        confirmPassword: values.confirmPassword,
      });
      if (result.challenge) {
        setPin("");
        setPending(result);
        setRetry(result.retryIn);
      } else finish();
    } catch (error) {
      setServerError(error.message);
    } finally {
      setLoading(false);
    }
  };

  if (pending?.challenge === "email-link")
    return (
      <section className="auth-page" aria-labelledby="mail-title">
        <header className="page__header auth-page__header">
          <h1 id="mail-title">Vérifie ton e-mail</h1>
          <p>
            Un lien valable {pending.expiresIn / 60} minutes a été envoyé à{" "}
            <strong className="verify-address">{values.email.trim()}</strong>.
          </p>
        </header>
        <div className="form">
          <p>
            Ouvre le lien, appuie sur « Continuer » et confirme ton mot de passe
            iSport pour créer ton compte.
          </p>
          <Link className="btn btn--primary" to="/login" replace>
            Déjà confirmé ? Se connecter
          </Link>
          <p>Rien reçu ? Regarde dans les courriers indésirables.</p>
          {serverError && (
            <p className="field__error" role="alert">
              {serverError}
            </p>
          )}
          <button
            className="match-text"
            type="button"
            disabled={loading || retry > 0}
            onClick={handleSubmit}
          >
            {retry ? "Renvoyer dans " + retry + " s" : "Renvoyer le lien"}
          </button>
          <button
            className="match-text"
            type="button"
            disabled={loading}
            onClick={() => {
              setPending(null);
              setServerError("");
            }}
          >
            Corriger mon e-mail
          </button>
        </div>
      </section>
    );

  if (pending)
    return (
      <section className="auth-page" aria-labelledby="verify-title">
        <header className="page__header auth-page__header">
          <h1 id="verify-title">Vérifie ton e-mail</h1>
          <p>
            Entre le code envoyé à{" "}
            <strong className="verify-address">{values.email.trim()}</strong>.
            Il est valable {pending.expiresIn / 60} minutes.
          </p>
        </header>
        <form className="form" onSubmit={verify}>
          <label className="verify-label" htmlFor="signup-pin">
            Code à 6 chiffres
          </label>
          <input
            id="signup-pin"
            className="verify-pin"
            autoFocus
            inputMode="numeric"
            autoComplete="one-time-code"
            placeholder="000000"
            value={pin}
            onChange={(e) =>
              setPin(e.target.value.replace(/[^0-9]/g, "").slice(0, 6))
            }
            required
          />
          {serverError && (
            <p className="field__error" role="alert">
              {serverError}
            </p>
          )}
          <Button type="submit" disabled={loading || pin.length !== 6}>
            {loading ? "Un instant…" : "Vérifier et créer mon compte"}
          </Button>
          <p>Rien reçu ? Vérifie tes courriers indésirables.</p>
          <button
            className="match-text"
            type="button"
            disabled={loading || retry > 0}
            onClick={handleSubmit}
          >
            {retry ? "Renvoyer dans " + retry + " s" : "Renvoyer un code"}
          </button>
          <button
            className="match-text"
            type="button"
            disabled={loading}
            onClick={() => {
              setPending(null);
              setPin("");
              setServerError("");
            }}
          >
            Corriger mon e-mail
          </button>
        </form>
      </section>
    );

  return (
    <section className="auth-page" aria-labelledby="register-title">
      <header className="page__header auth-page__header">
        <h1 id="register-title">Inscription</h1>
        <p>
          {options?.emailLinks
            ? "Firebase t’enverra un lien par e-mail. Confirme ton adresse avant de te connecter."
            : "Crée ton compte pour rejoindre des événements."}
        </p>
      </header>

      <form className="form" onSubmit={handleSubmit} noValidate>
        <fieldset className="signup-fields" disabled={loading}>
          {serverError && (
            <p className="field__error" role="alert">
              {serverError}
            </p>
          )}

          <Input
            label="Nom d'utilisateur"
            id="login"
            name="login"
            value={values.login}
            onChange={handleChange}
            error={errors.login}
            autoComplete="username"
          />
          <Input
            label="Email"
            id="email"
            name="email"
            type="email"
            value={values.email}
            onChange={handleChange}
            error={errors.email}
            autoComplete="email"
          />
          <Input
            label="Mot de passe"
            id="password"
            name="password"
            type="password"
            value={values.password}
            onChange={handleChange}
            error={errors.password}
            hint="8 caractères minimum."
            autoComplete="new-password"
          />
          <Input
            label="Confirmer le mot de passe"
            id="confirmPassword"
            name="confirmPassword"
            type="password"
            value={values.confirmPassword}
            onChange={handleChange}
            error={errors.confirmPassword}
            autoComplete="new-password"
          />
        </fieldset>
        <Button type="submit" disabled={loading}>
          {loading
            ? "Un instant…"
            : options?.emailLinks
              ? "Recevoir mon lien"
              : options?.emailCodes
                ? "Recevoir mon code"
                : "S'inscrire"}
        </Button>
      </form>
      <GoogleButton options={options} />

      <p className="auth-switch">
        Tu as déjà un compte ? <Link to="/login">Se connecter</Link>
      </p>
    </section>
  );
}
