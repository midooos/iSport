import { useEffect, useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import Card from "../components/Card.jsx";
import Badge from "../components/Badge.jsx";
import Input from "../components/Input.jsx";
import Button from "../components/Button.jsx";
import Welcome from "../components/Welcome.jsx";
import { useAuth } from "../context/useAuth.js";




import {
    fetchUnreadMessageCounts,
    fetchUpcomingEvents,
    joinEvent,
    leaveEvent
} from "../services/eventApi.js";

import { SPORTS } from "../utils/sports.js";
import { Arrow, Pin } from "../components/HomeIllustrations.jsx";


function normalizeSearch(value) {
    return value
        .toLowerCase()
        .normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "");
}


// ======================================
// 2. COMPOSANT POUR AFFICHER UN EVENEMENT
// ======================================

function EventCard(props) {

    const event = props.event;

    const date = new Date(event.startsAt);

    const day = date.getDate();

    const month = date.toLocaleDateString("fr-FR", {
        month: "short"
    });

    const time = date.toLocaleTimeString("fr-FR", {
        hour: "2-digit",
        minute: "2-digit"
    });

    // Calculer les places restantes
    const remaining = event.max - event.joined;

    let isFull = false;

    if (remaining <= 0) {
        isFull = true;
    }


    return (

        <Card className="event">

            <div className="event__date">

                <span className="event__day">
                    {day}
                </span>

                <span className="event__month">
                    {month}
                </span>

            </div>


            <div className="event__body">

                <h2 className="event__title">
                    <Link to={"/events/" + event.id}>
                        {event.title}
                    </Link>
                </h2>

                <p className="event__sport">
                    {event.sport}
                </p>

                <p className="event__place">
                    <Pin /><span>{event.place}, à {time}</span>
                </p>

            </div>


            <div className="event__status">

                {/* Afficher le nombre de places restantes */}

                {isFull === true ? (

                    <Badge variant="full">
                        Complet
                    </Badge>

                ) : (

                    <Badge variant="open">

                        {remaining}

                        {remaining > 1
                            ? " places restantes"
                            : " place restante"}

                    </Badge>

                )}


                {/* Bouton Quitter ou Rejoindre */}

                {(props.isOrganizer === true || event.joinedByMe === true) && (
                    <>
                        <Link
                            className="btn btn--secondary"
                            to={"/events/" + event.id + "/chat"}
                            state={{ eventTitle: event.title }}
                        >
                            Chat
                        </Link>
                        {props.unreadCount > 0 && (
                            <Badge variant="notification">
                                {props.unreadCount}
                                {" "}
                                {props.unreadCount === 1 ? "nouveau" : "nouveaux"}
                            </Badge>
                        )}
                    </>
                )}

                {props.isOrganizer === true && (
                    <Link
                        className="btn btn--secondary"
                        to={"/events/" + event.id + "/edit"}
                    >
                        Modifier
                    </Link>
                )}

                {event.joinedByMe === true ? (

                    <Button
                        variant="secondary"
                        onClick={function() {
                            props.onLeave(event.id);
                        }}
                        disabled={props.pending}
                    >

                        {props.pending === true
                            ? "En cours..."
                            : "Quitter"}

                    </Button>

                ) : (

                    <Button
                        onClick={function() {
                            props.onJoin(event.id);
                        }}
                        disabled={isFull === true || props.pending === true}
                    >

                        {props.pending === true
                            ? "En cours..."
                            : "Rejoindre"}

                    </Button>

                )}

            </div>

        </Card>

    );

}


// ======================================
// 3. COMPOSANT PRINCIPAL DASHBOARD
// ======================================

function Dashboard() {

    const { user, logout } = useAuth();
    const navigate = useNavigate();
    const location = useLocation();

    // Le message de confirmation n'est affiché qu'à l'utilisateur qui vient de créer l'événement
    const [message] = useState(() => {
        const state = location.state;
        if (state?.message && state.userId === user?.id) {
            return state.message;
        }
        return null;
    });

    // On efface le message de l'historique pour qu'il ne revienne pas au rechargement ni au bouton Retour
    useEffect(() => {
        if (location.state?.message) {
            navigate(location.pathname, { replace: true, state: null });
        }
    }, [location.state, location.pathname, navigate]);

    // Les événements
    const [events, setEvents] = useState([]);
    const [revision, setRevision] = useState(0);

    useEffect(() => {
        const refresh = () => setRevision(value => value + 1);
        window.addEventListener("isport:assistant-join", refresh);
        return () => window.removeEventListener("isport:assistant-join", refresh);
    }, []);

    // L'état du chargement
    const [status, setStatus] = useState("loading");

    // Le sport choisi dans le filtre ("" = tous les sports)
    const [sport, setSport] = useState("");

    // Les filtres supplémentaires de la recherche
    const [date, setDate] = useState("");
    const [locationFilter, setLocationFilter] = useState("");

    // Message d'erreur de chargement
    const [loadError, setLoadError] = useState("");

    // ID de l'événement en cours de modification
    const [pendingId, setPendingId] = useState(null);

    // Message d'erreur
    const [actionError, setActionError] = useState("");

    // Compteur de messages non lus, actualisé pendant que le dashboard reste ouvert.
    const [unreadCounts, setUnreadCounts] = useState({});
    const [notificationError, setNotificationError] = useState("");


    // ======================================
    // 4. RECUPERER LES EVENEMENTS (FILTRES PAR SPORT)
    // ======================================

    // Rechargé à chaque changement de sport : le filtre est fait par le back
    // (GET /api/events?sport=...)
    useEffect(function() {

        if (!user) {
            return;
        }

        // Si l'utilisateur change de sport avant la fin du chargement,
        // on ignore l'ancienne réponse pour ne pas afficher la mauvaise liste
        let ignore = false;

        async function getEvents() {

            setStatus("loading");
            setLoadError("");

            try {

                const data = await fetchUpcomingEvents(sport);

                if (ignore === false) {

                    setEvents(data);

                    setStatus("ready");

                }

            }
            catch (error) {

                if (ignore === false) {

                    if (error.status === 401) {
                        logout();
                        navigate("/login", {
                            replace: true,
                            state: { message: "Ta session a expiré. Reconnecte-toi." }
                        });
                        return;
                    }

                    setLoadError(error.message);

                    setStatus("error");

                }

            }

        }

        getEvents();

        return function() {
            ignore = true;
        };

    }, [sport, user, logout, navigate, revision]);

    useEffect(function() {
        if (!user) {
            return;
        }

        let ignore = false;

        async function loadUnreadCounts() {
            try {
                const counts = await fetchUnreadMessageCounts();
                if (ignore) return;

                const nextCounts = {};
                counts.forEach(function(item) {
                    nextCounts[item.eventId] = item.unreadCount;
                });
                setUnreadCounts(nextCounts);
                setNotificationError("");
            }
            catch (error) {
                if (ignore) return;
                if (error.status === 401) {
                    logout();
                    navigate("/login", {
                        replace: true,
                        state: { message: "Ta session a expiré. Reconnecte-toi." }
                    });
                    return;
                }
                setNotificationError(error.message);
            }
        }

        loadUnreadCounts();
        const interval = window.setInterval(loadUnreadCounts, 30000);

        return function() {
            ignore = true;
            window.clearInterval(interval);
        };
    }, [user, logout, navigate]);


    const normalizedLocation = normalizeSearch(locationFilter.trim());

    const filteredEvents = events.filter(function(event) {
        if (date !== "" && event.startsAt.slice(0, 10) !== date) {
            return false;
        }

        if (
            normalizedLocation !== ""
            && normalizeSearch(event.place).includes(normalizedLocation) === false
        ) {
            return false;
        }

        return true;
    });

    // Vérifier si un filtre est actif
    const isFiltering = sport !== "" || date !== "" || locationFilter !== "";


    function resetFilters() {
        setSport("");
        setDate("");
        setLocationFilter("");
    }


    // ======================================
    // 6. MODIFIER UN EVENEMENT DANS LA LISTE
    // ======================================

    function replaceEvent(updatedEvent) {

        const newEvents = [];

        for (let i = 0; i < events.length; i++) {

            if (events[i].id === updatedEvent.id) {

                newEvents.push(updatedEvent);

            } else {

                newEvents.push(events[i]);

            }

        }

        setEvents(newEvents);

    }


    // ======================================
    // 7. REJOINDRE OU QUITTER UN EVENEMENT
    // ======================================

    async function runAction(id, action) {

        setActionError("");

        setPendingId(id);

        try {

            const updatedEvent = await action(id);

            replaceEvent(updatedEvent);

        }
        catch (error) {

            if (error.status === 401) {
                logout();
                navigate("/login", {
                    replace: true,
                    state: { message: "Ta session a expiré. Reconnecte-toi." }
                });
                return;
            }

            setActionError(error.message);

        }
        finally {

            setPendingId(null);

        }

    }


    // Fonction pour rejoindre
    function handleJoin(id) {

        runAction(id, joinEvent);

    }


    // Fonction pour quitter
    function handleLeave(id) {

        runAction(id, leaveEvent);

    }


    // ======================================
    // 8. AFFICHAGE DE LA PAGE
    // ======================================

    return (

        <>

            <header className="page__header dashboard__header">
                <div>
                    <p className="dashboard__eyebrow"><Welcome login={user?.login} /></p>
                    <h1>On joue ?</h1>
                    <p>Des matchs proposés par les joueurs près de chez vous.</p>
                </div>

                <Link className="dashboard__create" to="/events/new">
                    Proposer une rencontre <Arrow />
                </Link>
            </header>

            {message && (
                <p className="notice" role="status">
                    {message}
                </p>
            )}


            <div className="dashboard__toolbar">
                <div className="dashboard__list-heading">
                    <h2>Les prochaines rencontres</h2>
                    {status === "ready" && (
                        <p>
                            {filteredEvents.length}
                            {" "}
                            {filteredEvents.length === 1 ? "événement" : "événements"}
                        </p>
                    )}
                </div>

                <div className="search" role="search">

                    <Input
                        as="select"
                        label="Filtrer par sport"
                        id="sport-filter"
                        name="sport"
                        value={sport}
                        onChange={function(event) {
                            setSport(event.target.value);
                        }}
                    >

                        <option value="">
                            Tous les sports
                        </option>

                        {SPORTS.map(function(sportName) {

                            return (

                                <option
                                    key={sportName}
                                    value={sportName}
                                >
                                    {sportName}
                                </option>

                            );

                        })}

                    </Input>

                    <Input
                        label="Filtrer par date"
                        id="date-filter"
                        name="date"
                        type="date"
                        value={date}
                        onChange={function(event) {
                            setDate(event.target.value);
                        }}
                    />

                    <Input
                        label="Filtrer par lieu"
                        id="location-filter"
                        name="location"
                        type="text"
                        value={locationFilter}
                        placeholder="Ville ou lieu"
                        onChange={function(event) {
                            setLocationFilter(event.target.value);
                        }}
                    />

                </div>
            </div>


            {/* Afficher une erreur d'action */}

            {actionError !== "" && (

                <p className="field__error action-error" role="alert">
                    {actionError}
                </p>

            )}

            {notificationError !== "" && (
                <p className="field__error action-error" role="alert">
                    {notificationError}
                </p>
            )}


            {/* Afficher le chargement */}

            {status === "loading" && (

                <p>
                    Chargement des événements...
                </p>

            )}


            {/* Afficher une erreur de chargement */}

            {status === "error" && (

                <p role="alert">
                    {loadError}
                </p>

            )}


            {/* Aucun événement du tout */}

            {status === "ready" && events.length === 0 && isFiltering === false && (

                <p>
                    Aucun événement à venir.

                    <Link to="/events/new">
                        Crée le premier.
                    </Link>

                </p>

            )}


            {/* Aucun événement pour les filtres choisis */}

            {status === "ready" && events.length === 0 && isFiltering === true && (

                <div className="search__empty">

                    <p>
                        Aucun événement à venir pour ces filtres.
                    </p>

                    <Button
                        variant="secondary"
                        onClick={resetFilters}
                    >
                        Réinitialiser les filtres
                    </Button>

                </div>

            )}


            {/* Aucun événement ne correspond aux filtres */}

            {status === "ready" && events.length > 0 && filteredEvents.length === 0 && (

                <div className="search__empty">

                    <p>
                        Aucun événement ne correspond à ces filtres.
                    </p>

                    <Button
                        variant="secondary"
                        onClick={resetFilters}
                    >
                        Réinitialiser les filtres
                    </Button>

                </div>

            )}


            {/* Afficher les événements */}

            {status === "ready" && filteredEvents.length > 0 && (

                <>

                    {/* Afficher les cartes */}

                    <ul className="event-list">

                        {filteredEvents.map(function(event) {

                            return (

                                <li key={event.id}>

                                    <EventCard
                                        event={event}

                                        pending={pendingId === event.id}

                                        onJoin={handleJoin}

                                        onLeave={handleLeave}

                                        isOrganizer={event.organizerId === user.id}

                                        unreadCount={unreadCounts[event.id] || 0}
                                    />

                                </li>

                            );

                        })}

                    </ul>

                </>

            )}

        </>

    );

}

export default Dashboard;
