import { useEffect, useRef, useState } from "react";
import PublicHeader, { RegisterLink, Wordmark } from "../components/PublicHeader.jsx";
import Welcome from "../components/Welcome.jsx";
import { getPublicEvents } from "../services/api.js";
import { Arrow, Pin, Steps } from "../components/HomeIllustrations.jsx";
import "./PublicHome.css";

const sports = [
  { name: "Football", image: "football" },
  { name: "Tennis", image: "tennis" },
  { name: "Padel", image: "padel" },
  { name: "Basket", image: "basket", value: "Basketball" },
];

const month = new Intl.DateTimeFormat("fr-FR", { month: "short" });
const fullDate = new Intl.DateTimeFormat("fr-FR", { dateStyle: "long" });

function EventCard({ event }) {
  const { title, startsAt, location, availablePlaces } = event;
  const date = new Date(startsAt);
  const time = startsAt.slice(11, 16).replace(":", "h");
  const city = location.split(",").at(-1).trim() || location;

  return (
    <li className="home-event">
      <time dateTime={startsAt} aria-label={fullDate.format(date) + " à " + time}>
        <b>{date.getDate()}</b>
        {month.format(date)}
      </time>
      <div>
        <h3>{title}</h3>
        <p title={location}><Pin /><span>{city} ·&nbsp;{time}</span></p>
        <strong>{availablePlaces === 0 ? "Complet" :
          availablePlaces === 1 ? "1 place libre" : availablePlaces + " places libres"}</strong>
      </div>
    </li>
  );
}

function Upcoming({ sport, onReset }) {
  const [events, setEvents] = useState(null);
  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let pending;
    async function load() {
      pending?.abort();
      const controller = new AbortController();
      pending = controller;
      try {
        const data = await getPublicEvents(sport?.value ?? sport?.name, controller.signal);
        if (!controller.signal.aborted) {
          setEvents(data);
          setFailed(false);
        }
      } catch {
        if (!controller.signal.aborted) setFailed(true);
      }
    }
    load();
    const timer = setInterval(() => { if (!document.hidden) load(); }, 60000);
    window.addEventListener("focus", load);
    return () => {
      clearInterval(timer);
      window.removeEventListener("focus", load);
      pending?.abort();
    };
  }, [sport, attempt]);

  return (
    <>
      <div className="home-events-header">
        <h2 id="events-heading">
          {events?.length === 3 && !failed ? "Les 3 prochains événements" : "Les prochains événements"}
          {sport && " · " + sport.name}
        </h2>
        {sport && <button type="button" onClick={onReset}>Tous les sports</button>}
      </div>
      <div aria-live="polite" aria-atomic="true">
        {failed ? (
          <p>Rencontres indisponibles pour le moment.{" "}
            <button type="button" onClick={() => { setFailed(false); setAttempt(attempt + 1); }}>
              Réessayer
            </button>
          </p>
        ) : !events ? (
          <p>Chargement des rencontres…</p>
        ) : !events.length ? (
          <p>{sport ? "Aucune rencontre prévue pour ce sport. Essaie un autre sport." :
            "Aucune rencontre prévue pour le moment. Reviens bientôt !"}</p>
        ) : (
          <ul className="home-event-list">
            {events.map((event, index) => <EventCard key={index} event={event} />)}
          </ul>
        )}
      </div>
    </>
  );
}

export default function PublicHome() {
  const [sport, setSport] = useState(null);
  const invite = new URLSearchParams(location.search).get('partie');
  const code = /^[1-9]\d{0,14}$/.test(invite)?invite:null;
  useEffect(()=>{if(code)sessionStorage.setItem('play-invite',code)},[code]);
  const results = useRef(null);

  function selectSport(next) {
    setSport(next);
    results.current.focus({ preventScroll: true });
    results.current.scrollIntoView({ block: "start" });
  }

  return (
    <div className="public-home">
      <a className="skip-link" href="#contenu">Aller au contenu</a>
      <PublicHeader />

      <main id="contenu">
        <div className="home-hero">
          <div className="home-wrap">
            <h1>Trouve ton sport. <span>Rejoins le jeu.</span></h1>
            <p><Welcome /> {code?"Invitation à la partie #"+code+" · Connecte-toi pour voir les places.":"Seul ou entre amis, trouvez les joueurs qui manquent et réservez votre terrain."}</p>
            {code&&<a className="invite-login" href="/login">Voir la partie après connexion →</a>}
            <RegisterLink>
              Créer un compte pour commencer <Arrow />
            </RegisterLink>
          </div>
        </div>

        <section className="home-wrap home-events" id="rencontres" aria-labelledby="events-heading"
          tabIndex={-1} ref={results}>
          <Upcoming key={sport?.name ?? "all"} sport={sport} onReset={() => selectSport(null)} />
        </section>

        <section className="home-wrap home-sports" aria-labelledby="sports-heading">
          <h2 id="sports-heading">Quel sport te tente ?</h2>
          <div className="home-sport-grid">
            {sports.map(item => (
              <button key={item.name} type="button" aria-pressed={item === sport}
                aria-controls="rencontres" aria-label={"Voir les rencontres de " + item.name}
                onClick={() => selectSport(item)}>
                <img src={"/home/" + item.image + ".webp"} alt="" loading="lazy" />
                {item.name} <span><Arrow /></span>
              </button>
            ))}
          </div>
        </section>

        <section className="home-guide" aria-labelledby="guide-heading">
          <div className="home-wrap">
            <h2 id="guide-heading">Comment ça marche ?</h2>
            <Steps />
            <RegisterLink />
          </div>
        </section>
      </main>
      <footer>
        <div className="home-wrap"><Wordmark /><a href="/confidentialite.html">Confidentialité</a><span>© iSport</span></div>
      </footer>
    </div>
  );
}
