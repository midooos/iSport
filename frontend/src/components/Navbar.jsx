
import { NavLink, useNavigate } from "react-router-dom";
import { useAuth } from "../context/useAuth.js";
import Button from "./Button.jsx";
import { Wordmark } from "./PublicHeader.jsx";

export default function Navbar() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  function handleLogout() {
    logout();
    navigate("/login");
  }

  return (
    <header className="navbar">
      <div className="navbar__inner">

        <NavLink to="/" className="navbar__brand" aria-label="iSport — Accueil">
          <Wordmark />
        </NavLink>

        <nav className="navbar__links">
          <NavLink to="/" end>
            Événements
          </NavLink>

          <NavLink to="/events/new">
            Créer un événement
          </NavLink>
        </nav>

        <div className="navbar__auth">
          {user ? (
            <>
              <NavLink to="/profile" className="navbar__profile-link" title="Mon profil">
                <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <circle cx="12" cy="7" r="4" />
                  <path d="M4 21v-1a8 7 0 0 1 16 0v1" />
                </svg>
                <span>{user.login}</span>
              </NavLink>

              <Button
                variant="secondary"
                onClick={handleLogout}
              >
                Se déconnecter
              </Button>
            </>
          ) : (
            <>
              <NavLink to="/login">
                Connexion
              </NavLink>

              <NavLink to="/register" className="navbar__cta">
                Inscription
              </NavLink>
            </>
          )}
        </div>

      </div>
    </header>
  );
}
