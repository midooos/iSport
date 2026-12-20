import { Link } from "react-router-dom";

export function Wordmark() {
  return <span className="home-brand"><span>i</span>Sport</span>;
}

export function RegisterLink({ children = "Créer un compte" }) {
  return (
    <Link className="home-cta" to="/register" onClick={() => window.scrollTo(0, 0)}>
      {children}
    </Link>
  );
}

export default function PublicHeader({ linkHome = false }) {
  return (
    <header className="home-wrap home-header">
      {linkHome ? (
        <Link className="auth-brand" to="/" aria-label="iSport — Accueil"><Wordmark /></Link>
      ) : <Wordmark />}
      <nav aria-label="Compte">
        <Link to="/login">Connexion</Link>
        <RegisterLink />
      </nav>
    </header>
  );
}
