import { NavLink, useNavigate } from "react-router-dom";
import { useAuth } from "../context/useAuth.js";
import { useState, useRef, useEffect } from "react";
import "../pro/account.css";
import NotificationBell from "./NotificationBell.jsx";
import { Wordmark } from "./PublicHeader.jsx";
import { ProfileAvatar } from "./ProfilePhoto.jsx";

export default function Navbar() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const [open, setOpen] = useState(false);
  const wrap = useRef(null);
  useEffect(() => {
    if (!open) return;
    function close(e) {
      if (e.key === "Escape") {
        setOpen(false);
        wrap.current?.querySelector("button")?.focus();
      } else if (!wrap.current?.contains(e.target)) setOpen(false);
    }
    document.addEventListener("pointerdown", close);
    document.addEventListener("keydown", close);
    return () => {
      document.removeEventListener("pointerdown", close);
      document.removeEventListener("keydown", close);
    };
  }, [open]);

  function handleLogout() {
    setOpen(false);
    logout();
    navigate("/login", { replace: true });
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
          {user?.role === "admin" && <NavLink to="/admin">Admin</NavLink>}
        </nav>

        <div className="navbar__auth">
          {user ? (
            <>
              <NotificationBell />
              <div
                className="user-switch"
                ref={wrap}
                onBlur={(e) => {
                  if (!e.currentTarget.contains(e.relatedTarget))
                    setOpen(false);
                }}
              >
                <button
                  type="button"
                  aria-label="Mon compte"
                  aria-expanded={open}
                  className="navbar__profile-link"
                  onClick={() => setOpen((v) => !v)}
                >
                  <ProfileAvatar />
                  <span>{user.login}</span>
                </button>
                {open && (
                  <div className="user-options">
                    <strong>{user.login}</strong>
                    <NavLink to="/profile" onClick={() => setOpen(false)}>
                      Mon profil
                    </NavLink>
                    <button type="button" onClick={handleLogout}>
                      Déconnexion
                    </button>
                  </div>
                )}
              </div>
            </>
          ) : (
            <>
              <NavLink to="/login">Connexion</NavLink>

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
