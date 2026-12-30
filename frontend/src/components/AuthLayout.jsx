import { Link, Outlet } from "react-router-dom";
import PublicHeader, { Wordmark } from "./PublicHeader.jsx";
import "./AuthLayout.css";

export default function AuthLayout() {
  return (
    <div className="public-home auth-layout">
      <a className="skip-link" href="#contenu">Aller au contenu</a>
      <PublicHeader linkHome />
      <main id="contenu">
        <div className="auth-panel">
          <div className="auth-photo" aria-hidden="true">
            <p>Trouve ton sport. <span>Rejoins le jeu.</span></p>
          </div>
          <Outlet />
        </div>
      </main>
      <footer>
        <div className="home-wrap">
          <Wordmark />
          <nav aria-label="Événements">
            <Link to="/">Événements</Link>
            <Link to="/events/new">Créer un événement</Link>
          </nav>
          <a href="/confidentialite.html">Confidentialité</a><span>© iSport</span>
        </div>
      </footer>
    </div>
  );
}
