import { useEffect, useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import Card from "../components/Card.jsx";
import Badge from "../components/Badge.jsx";
import {Discover,Bookmark} from "../pro/Discovery";
import {useDiscovery} from "../pro/useDiscovery";
import Button from "../components/Button.jsx";
import Welcome from "../components/Welcome.jsx";
import { useAuth } from "../context/useAuth.js";
import { useNotifications } from "../context/useNotifications.js";




import {
    fetchUpcomingEvents,
    joinEvent,
    leaveEvent
} from "../services/eventApi.js";


import { Arrow, Pin } from "../components/HomeIllustrations.jsx";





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
                        {event.title}{event.urgent&&<span className="pilot-needed">Joueur recherché</span>}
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
                <Bookmark event={event} model={props.model} />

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
        const sync = ({detail})=>{if (detail.kind==='game' || detail.kind==='connected')refresh()}
        window.addEventListener("isport:assistant-join", refresh);
        window.addEventListener("pilot:live",sync);
        return () => {window.removeEventListener("isport:assistant-join", refresh);window.removeEventListener("pilot:live",sync)};
    }, []);

    // L'état du chargement
    const [status, setStatus] = useState("loading");

    const model = useDiscovery(user,events,location.search);
    const {filteredEvents, isFiltering, resetFilters} = model;

    // Message d'erreur de chargement
    const [loadError, setLoadError] = useState("");

    // ID de l'événement en cours de modification
    const [pendingId, setPendingId] = useState(null);

    // Message d'erreur
    const [actionError, setActionError] = useState("");

    const { counts: unreadCounts, refresh: refreshNotifications } = useNotifications();


    // ======================================
    // Une seule liste pour toutes les combinaisons de filtres.
    useEffect(function() {

        if (!user) {
            return;
        }

        let ignore = false;

        async function getEvents() {

            setStatus(value=>value==="ready"?"ready":"loading");
            setLoadError("");

            try {

                const data = await fetchUpcomingEvents();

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

    }, [user, logout, navigate, revision]);


    function replaceEvent(updatedEvent) {

        const newEvents = [];

        for (let i = 0; i < events.length; i++) {

            if (events[i].id === updatedEvent.id) {

                newEvents.push({...events[i],...updatedEvent});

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
            refreshNotifications();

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
                    <h1>On joue où ?</h1>
                    <p>Trouve ton équipe ou lance une rencontre.</p>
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


            <div className="pilot-entry">
             <Link to="/venues"><b>Réserver un terrain</b><span>Créneaux, tarifs et disponibilités →</span></Link>
             <Link to="/players"><b>Trouver des joueurs</b><span>Par ville, sport et niveau →</span></Link>
            </div>
            <Discover model={model} ready={status==="ready"}/>

            {/* Afficher une erreur d'action */}

            {actionError !== "" && (

                <p className="field__error action-error" role="alert">
                    {actionError}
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


            {status==="ready" && filteredEvents.length===0 && isFiltering && (
                <div className="search__empty">
                    <p>{model.filters.scope==="favoris"&&!model.saved?.length
                        ?"Pas encore de favori. Utilise le marque-page d’une rencontre pour la garder ici."
                        :model.filters.scope==="agenda"
                        ?"Rien dans ton agenda pour cette recherche."
                        :"Aucune rencontre pour ces critères. Essaie un autre créneau ou propose le tien."}</p>
                    <Button variant="secondary" onClick={resetFilters}>Voir toutes les rencontres</Button>
                    <Link to="/events/new">Proposer une rencontre</Link>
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

                                    <EventCard model={model}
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
