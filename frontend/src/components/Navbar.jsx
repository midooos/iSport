
import { NavLink, useNavigate } from "react-router-dom";
import { useAuth } from "../context/useAuth.js";
import Button from "./Button.jsx";
import NotificationBell from "./NotificationBell.jsx";
import { Wordmark } from "./PublicHeader.jsx";
import { ProfileAvatar } from "./ProfilePhoto.jsx";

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

          <NavLink to="/players">Joueurs</NavLink>
          <NavLink to="/venues">Terrains</NavLink>
          {user?.role==='admin'&&<NavLink to="/admin">Admin</NavLink>}
        </nav>

        <div className="navbar__auth">
          {user ? (
            <>
              <NotificationBell />
              <NavLink to="/profile" className="navbar__profile-link" title="Mon profil">
                <ProfileAvatar />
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
