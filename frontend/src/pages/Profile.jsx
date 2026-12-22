import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import Button from "../components/Button.jsx";
import Card from "../components/Card.jsx";
import Input from "../components/Input.jsx";
import { useAuth } from "../context/useAuth.js";
import {
  changePassword,
  getMe,
  updateMe,
} from "../services/api.js";
import {
  validatePasswordChange,
  validateProfile,
} from "../utils/validation.js";
import { getAssistantData } from "../services/assistantApi.js";

const AVATARS = [
  { id: "football", label: "Football", emoji: "⚽" },
  { id: "basketball", label: "Basketball", emoji: "🏀" },
  { id: "tennis", label: "Tennis", emoji: "🎾" },
  { id: "volleyball", label: "Volleyball", emoji: "🏐" },
  { id: "running", label: "Course", emoji: "🏃" },
  { id: "strength", label: "Musculation", emoji: "🏋️" },
];

function readAvatar(userId) {
  const savedAvatar = localStorage.getItem(`isport:avatar:${userId}`);
  return AVATARS.some((avatar) => avatar.id === savedAvatar)
    ? savedAvatar
    : AVATARS[0].id;
}

export default function Profile() {
  const { user, logout, updateUser } = useAuth();
  const navigate = useNavigate();
  const [selectedAvatar, setSelectedAvatar] = useState(() => readAvatar(user.id));
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState("");
  const [profileValues, setProfileValues] = useState({
    login: user.login,
    email: user.email,
  });
  const [profileErrors, setProfileErrors] = useState({});
  const [profileError, setProfileError] = useState("");
  const [profileNotice, setProfileNotice] = useState("");
  const [profilePending, setProfilePending] = useState(false);
  const [passwordValues, setPasswordValues] = useState({
    currentPassword: "",
    newPassword: "",
    confirmPassword: "",
  });
  const [passwordErrors, setPasswordErrors] = useState({});
  const [passwordError, setPasswordError] = useState("");
  const [passwordNotice, setPasswordNotice] = useState("");
  const [passwordPending, setPasswordPending] = useState(false);
  const [stats, setStats] = useState(null);
  const avatar = AVATARS.find((option) => option.id === selectedAvatar) ?? AVATARS[0];

  const handleAvatarChange = (avatarId) => {
    localStorage.setItem(`isport:avatar:${user.id}`, avatarId);
    setSelectedAvatar(avatarId);
  };

  useEffect(() => {
    let ignore = false;

    Promise.all([
      getMe(),
      getAssistantData("analytics")
    ]).then(([profile, activity]) => {
      if (ignore) return;
      updateUser(profile);
      setProfileValues({ login: profile.login, email: profile.email });
      setStats(activity);
    }).catch((error) => {
      if (ignore) return;
      if (error.status === 401) {
        logout();
        navigate("/login", {
          replace: true,
          state: { message: "Ta session a expiré. Reconnecte-toi." }
        });
        return;
      }
      setLoadError(error.message);
    }).finally(() => {
      if (!ignore) setLoading(false);
    });

    return () => {
      ignore = true;
    };
  }, [logout, navigate, updateUser]);

  function handleUnauthorized(error) {
    if (error.status !== 401) return false;
    logout();
    navigate("/login", {
      replace: true,
      state: { message: "Ta session a expiré. Reconnecte-toi." }
    });
    return true;
  }

  function changeProfile(event) {
    const { name, value } = event.target;
    setProfileValues((current) => ({ ...current, [name]: value }));
  }

  async function handleProfileSubmit(event) {
    event.preventDefault();
    setProfileNotice("");
    setProfileError("");

    const errors = validateProfile(profileValues);
    setProfileErrors(errors);
    if (Object.keys(errors).length > 0) return;

    setProfilePending(true);
    try {
      const updated = await updateMe({
        login: profileValues.login.trim(),
        email: profileValues.email.trim(),
      });
      updateUser(updated);
      setProfileValues({ login: updated.login, email: updated.email });
      setProfileNotice("Profil modifié avec succès.");
    } catch (error) {
      if (!handleUnauthorized(error)) setProfileError(error.message);
    } finally {
      setProfilePending(false);
    }
  }

  function changePasswordValue(event) {
    const { name, value } = event.target;
    setPasswordValues((current) => ({ ...current, [name]: value }));
  }

  async function handlePasswordSubmit(event) {
    event.preventDefault();
    setPasswordNotice("");
    setPasswordError("");

    const errors = validatePasswordChange(passwordValues);
    setPasswordErrors(errors);
    if (Object.keys(errors).length > 0) return;

    setPasswordPending(true);
    try {
      await changePassword(passwordValues);
      setPasswordValues({
        currentPassword: "",
        newPassword: "",
        confirmPassword: "",
      });
      setPasswordNotice("Mot de passe modifié avec succès.");
    } catch (error) {
      if (!handleUnauthorized(error)) setPasswordError(error.message);
    } finally {
      setPasswordPending(false);
    }
  }

  return (
    <div className="profile-page">
      <header className="page__header">
        <h1>Mon profil</h1>
        <p>Les informations de ton compte.</p>
      </header>

      <Card as="section" className="profile">
        {loading && <p role="status">Vérification du profil...</p>}
        {loadError && <p className="field__error" role="alert">{loadError}</p>}

        <div className="profile__header">
          <span className="profile__avatar" aria-hidden="true">
            {avatar.emoji}
          </span>
          <div>
            <h2 className="profile__title">Mon compte</h2>
            <p className="profile__subtitle">Tes informations personnelles</p>
          </div>
        </div>

        <dl className="profile__details">
          <div className="profile__item">
            <dt>Nom d'utilisateur</dt>
            <dd>{user.login}</dd>
          </div>
          <div className="profile__item">
            <dt>Email</dt>
            <dd>{user.email}</dd>
          </div>
        </dl>

        <section className="profile__activity" aria-labelledby="activity-title">
          <h3 id="activity-title">Mon activité</h3>
          {loading && <p role="status">Chargement des statistiques...</p>}
          {stats && (
            <dl className="profile__stats">
              <div className="profile__stat">
                <dt>Événements rejoints</dt>
                <dd>{stats.joined}</dd>
              </div>
              <div className="profile__stat">
                <dt>Événements créés</dt>
                <dd>{stats.created}</dd>
              </div>
              <div className="profile__stat">
                <dt>Rencontres commencées</dt>
                <dd>{stats.completed}</dd>
              </div>
            </dl>
          )}
          <Link className="btn btn--secondary profile__history-link" to="/profile/history">
            Voir l'historique de mes événements
          </Link>
        </section>

        <div className="profile__avatar-picker">
          <h3>Choisis ton avatar</h3>
          <p>Ton choix est enregistré dans ce navigateur.</p>
          <div className="profile__avatar-options" role="group" aria-label="Choisir un avatar">
            {AVATARS.map((option) => (
              <button
                key={option.id}
                type="button"
                className="profile__avatar-option"
                aria-label={option.label}
                aria-pressed={selectedAvatar === option.id}
                onClick={() => handleAvatarChange(option.id)}
              >
                <span aria-hidden="true">{option.emoji}</span>
              </button>
            ))}
          </div>
        </div>

        <section className="profile__section">
          <h3>Modifier mes informations</h3>
          <form className="form profile__form" onSubmit={handleProfileSubmit} noValidate>
            <Input
              label="Nom d'utilisateur"
              id="profile-login"
              name="login"
              type="text"
              value={profileValues.login}
              onChange={changeProfile}
              error={profileErrors.login}
              autoComplete="username"
            />
            <Input
              label="Email"
              id="profile-email"
              name="email"
              type="email"
              value={profileValues.email}
              onChange={changeProfile}
              error={profileErrors.email}
              autoComplete="email"
            />
            {profileError && <p className="field__error" role="alert">{profileError}</p>}
            {profileNotice && <p className="notice" role="status">{profileNotice}</p>}
            <Button type="submit" disabled={profilePending}>
              {profilePending ? "Modification en cours..." : "Enregistrer les informations"}
            </Button>
          </form>
        </section>

        <section className="profile__section">
          <h3>Modifier mon mot de passe</h3>
          <form className="form profile__form" onSubmit={handlePasswordSubmit} noValidate>
            <Input
              label="Mot de passe actuel"
              id="current-password"
              name="currentPassword"
              type="password"
              value={passwordValues.currentPassword}
              onChange={changePasswordValue}
              error={passwordErrors.currentPassword}
              autoComplete="current-password"
            />
            <Input
              label="Nouveau mot de passe"
              id="new-password"
              name="newPassword"
              type="password"
              value={passwordValues.newPassword}
              onChange={changePasswordValue}
              error={passwordErrors.newPassword}
              hint="8 caractères minimum."
              autoComplete="new-password"
            />
            <Input
              label="Confirmer le nouveau mot de passe"
              id="confirm-password"
              name="confirmPassword"
              type="password"
              value={passwordValues.confirmPassword}
              onChange={changePasswordValue}
              error={passwordErrors.confirmPassword}
              autoComplete="new-password"
            />
            {passwordError && <p className="field__error" role="alert">{passwordError}</p>}
            {passwordNotice && <p className="notice" role="status">{passwordNotice}</p>}
            <Button type="submit" disabled={passwordPending}>
              {passwordPending ? "Modification en cours..." : "Modifier le mot de passe"}
            </Button>
          </form>
        </section>
      </Card>
    </div>
  );
}
