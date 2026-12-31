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

export default function Register() {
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
        <p>Crée ton compte pour rejoindre des événements.</p>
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
