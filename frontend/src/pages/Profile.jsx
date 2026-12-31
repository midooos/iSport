import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import Button from "../components/Button.jsx";
import Card from "../components/Card.jsx";
import { ProfileMatches } from "../pro/Discovery";
import { PlayerCard } from "../pro/PlayerCard";
import { Verification } from "../pro/Identity";
import { useOptions } from "../pro/useIdentity";
import { call } from "../pro/api";
import { PhotoEditor } from "../components/ProfilePhoto.jsx";
import Input from "../components/Input.jsx";
import { useAuth } from "../context/useAuth.js";
import { changePassword, getMe, updateMe } from "../services/api.js";
import {
  validatePasswordChange,
  validateProfile,
} from "../utils/validation.js";
import { getAssistantData } from "../services/assistantApi.js";

import { Tabs } from "../pro/Common";
import { Preferences } from "../pro/Players";
export default function Profile() {
  const [tab, setTab] = useState(
    window.location.hash === "#verify"
      ? "Compte et sécurité"
      : window.location.hash === "#sport"
        ? "Profil sportif"
        : "Vue d’ensemble",
  );
  const { user, logout, updateUser } = useAuth();
  const navigate = useNavigate();
  function openTab(label) {
    setTab(label);
    requestAnimationFrame(() =>
      document
        .querySelector(".player-profile .pilot-tabs")
        ?.scrollIntoView({ block: "start" }),
    );
  }
  const [identity, setIdentity] = useState(null);
  const options = useOptions();
  useEffect(() => {
    let active = true;
    call("identity")
      .then((value) => {
        if (active) setIdentity(value);
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [user.id, user.email]);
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

  useEffect(() => {
    let ignore = false;

    Promise.all([getMe(), getAssistantData("analytics")])
      .then(([profile, activity]) => {
        if (ignore) return;
        updateUser(profile);
        setProfileValues({ login: profile.login, email: profile.email });
        setStats(activity);
      })
      .catch((error) => {
        if (ignore) return;
        if (error.status === 401) {
          logout();
          navigate("/login", {
            replace: true,
            state: { message: "Ta session a expiré. Reconnecte-toi." },
          });
          return;
        }
        setLoadError(error.message);
      })
      .finally(() => {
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
      state: { message: "Ta session a expiré. Reconnecte-toi." },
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
    <div className="player-profile">
      <PlayerCard
        user={user}
        identity={identity}
        edit={() => openTab("Profil sportif")}
      />
      <Tabs
        labels={[
          "Vue d’ensemble",
          "Profil sportif",
          "Notifications",
          "Compte et sécurité",
        ]}
        value={tab}
        onChange={setTab}
      />
      <Card as="section" className="profile">
        {loading && <p role="status">Vérification du profil...</p>}
        {loadError && (
          <p className="field__error" role="alert">
            {loadError}
          </p>
        )}
        {tab === "Vue d’ensemble" && (
          <>
              <ProfileMatches uid={user.id} edit={openTab} />
            <div className="account-line">
              <span>{user.email}</span>
              <button
                type="button"
                onClick={() => openTab("Compte et sécurité")}
              >
                {identity && !identity.emailVerified && options?.emailCodes
                  ? "Vérifier mon adresse"
                  : "Gérer mon compte"}
              </button>
            </div>

            <section
              className="profile__activity"
              aria-labelledby="activity-title"
            >
              <h3 id="activity-title">Mon activité · Événements</h3>
              {loading && <p role="status">Chargement des statistiques...</p>}
              {stats && (
                <dl className="profile__stats">
                  <div className="profile__stat">
                    <dt>Rejoints</dt>
                    <dd>{stats.joined}</dd>
                  </div>
                  <div className="profile__stat">
                    <dt>Créés</dt>
                    <dd>{stats.created}</dd>
                  </div>
                  <div className="profile__stat">
                    <dt>Commencés</dt>
                    <dd>{stats.completed}</dd>
                  </div>
                </dl>
              )}
              <Link
                className="btn btn--secondary profile__history-link"
                to="/profile/history"
              >
                Voir l'historique de mes événements
              </Link>
            </section>

            <div className="pilot-actions">
              <Link to="/players">Mes amis →</Link>
              <Link to="/venues">Mes réservations →</Link>
            </div>
            <PhotoEditor onUnauthorized={handleUnauthorized} />
          </>
        )}
        {["Profil sportif", "Notifications"].includes(tab) && (
          <Preferences tab={tab} />
        )}
        {tab === "Compte et sécurité" && (
          <>
            <Verification
              key={user.email}
              state={identity}
              update={setIdentity}
              email={user.email}
              options={options}
            />
            <section className="profile__section">
              <h3>Modifier mes informations</h3>
              <form
                className="form profile__form"
                onSubmit={handleProfileSubmit}
                noValidate
              >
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
                  disabled={identity?.googleLinked}
                  name="email"
                  type="email"
                  value={profileValues.email}
                  onChange={changeProfile}
                  error={profileErrors.email}
                  autoComplete="email"
                />
                {profileError && (
                  <p className="field__error" role="alert">
                    {profileError}
                  </p>
                )}
                {profileNotice && (
                  <p className="notice" role="status">
                    {profileNotice}
                  </p>
                )}
                <Button type="submit" disabled={profilePending}>
                  {profilePending
                    ? "Modification en cours..."
                    : "Enregistrer les informations"}
                </Button>
              </form>
            </section>

            {!identity?.googleOnly && (
              <section className="profile__section">
                <h3>Modifier mon mot de passe</h3>
                <form
                  className="form profile__form"
                  onSubmit={handlePasswordSubmit}
                  noValidate
                >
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
                  {passwordError && (
                    <p className="field__error" role="alert">
                      {passwordError}
                    </p>
                  )}
                  {passwordNotice && (
                    <p className="notice" role="status">
                      {passwordNotice}
                    </p>
                  )}
                  <Button type="submit" disabled={passwordPending}>
                    {passwordPending
                      ? "Modification en cours..."
                      : "Modifier le mot de passe"}
                  </Button>
                </form>
              </section>
            )}
          </>
        )}
      </Card>
    </div>
  );
}
