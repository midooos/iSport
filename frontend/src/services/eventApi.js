import { getToken, readJsonResponse, requestApi } from "./api.js";

// Données de test utilisées lorsque USE_MOCK est activé.
// La liste des événements (avec le filtre par sport) utilise déjà le vrai back.
const USE_MOCK = false;

// ======================================
// 1. LES EVENEMENTS DE TEST
// ======================================

const MOCK_EVENTS = [
    {
        id: 1,
        title: "Foot à 5",
        sport: "Football",
        place: "Complexe du Lac 2, Tunis",
        startsAt: "2026-11-21T18:00",
        joined: 8,
        max: 10,
        joinedByMe: false
    },
    {
        id: 2,
        title: "Basket 3x3",
        sport: "Basketball",
        place: "Parc du Belvédère, Tunis",
        startsAt: "2026-11-22T10:30",
        joined: 6,
        max: 6,
        joinedByMe: false
    },
    {
        id: 3,
        title: "Sortie running",
        sport: "Running",
        place: "Corniche de La Marsa",
        startsAt: "2026-11-25T07:00",
        joined: 3,
        max: 15,
        joinedByMe: true
    },
    {
        id: 4,
        title: "Tournoi de padel",
        sport: "Padel",
        place: "Centre sportif El Menzah",
        startsAt: "2026-11-28T17:00",
        joined: 2,
        max: 8,
        joinedByMe: false
    }
];

// ======================================
// 2. TRANSFORMER LES DONNEES DU BACKEND
// ======================================

// Le back renvoie l'objet événement du contrat d'API (docs/api-contract.md) :
// { id, title, sport, date, time, location, maxParticipants, participantsCount, status, organizer, joined }
// On le transforme dans le format utilisé par les pages du front.
async function flags() {
    const response = await requestApi("/api/matches", { headers: authHeaders() });
    return readJsonResponse(response, "Impossible de vérifier la liste d’attente.");
}

function toEvent(event) {
    return {
        id: event.id,
        title: event.title,
        sport: event.sport,
        urgent: event.urgent,waiting: event.waiting,
        place: event.location,
        startsAt: event.date + "T" + event.time,
        joined: event.participantsCount ?? 0,
        max: event.maxParticipants,
        joinedByMe: event.joined ?? false,
        organizerId: event.organizer?.id ?? null,
        organizerLogin: event.organizer?.login ?? ""
    };
}

// ======================================
// 3. GERER LES HEADERS ET LE TOKEN
// ======================================

function authHeaders() {
    const token = getToken();

    const headers = {
        "Content-Type": "application/json"
    };

    if (token) {
        headers.Authorization = "Bearer " + token;
    }

    return headers;
}

// ======================================
// 4. ATTENDRE QUELQUES MILLISECONDES
// ======================================

function wait(milliseconds) {
    return new Promise(function(resolve) {
        setTimeout(resolve, milliseconds);
    });
}

// ======================================
// 5. RECUPERER LES EVENEMENTS
// ======================================

// GET /api/events : événements à venir, triés par date
// GET /api/events?sport=Football : seulement ceux de ce sport
// Si sport est vide, tous les sports sont renvoyés.
export async function fetchUpcomingEvents(sport) {
    let url = "/api/events";

    if (sport !== undefined && sport !== "") {
        url = url + "?sport=" + encodeURIComponent(sport);
    }

    const response = await requestApi(url, {
        headers: authHeaders()
    });

    const data = await readJsonResponse(response, "Impossible de charger les événements.");

    if (!Array.isArray(data)) {
        throw new Error("La liste des événements reçue est invalide.");
    }
    const extra = await flags();
    const urgent = new Set(extra.urgent);
    const waiting = new Set(extra.waiting);
    return data.map(event => toEvent({ ...event, urgent: urgent.has(event.id), waiting: waiting.has(event.id) }));
}

export async function fetchEventHistory() {
    const response = await requestApi("/api/events/history", {
        headers: authHeaders()
    });

    const data = await readJsonResponse(response, "Impossible de charger l'historique des événements.");

    if (!Array.isArray(data)) {
        throw new Error("La liste de l'historique reçue est invalide.");
    }
    return data.map(toEvent);
}

export async function fetchEvent(id) {
    const response = await requestApi("/api/events/" + id, {
        headers: authHeaders()
    });
    const data = await readJsonResponse(response, "Impossible de charger l'événement.");
    const extra = await flags();
    return toEvent({ ...data, waiting: extra.waiting.includes(data.id), urgent: extra.urgent.includes(data.id) });
}

export async function fetchEventParticipants(id) {
    const response = await requestApi("/api/events/" + id + "/participants", {
        headers: authHeaders()
    });
    const data = await readJsonResponse(response, "Impossible de charger les participants.");
    if (!Array.isArray(data)) {
        throw new Error("La liste des participants reçue est invalide.");
    }
    const attendance = await requestApi("/api/events/" + id + "/attendance", { headers: authHeaders() });
    const marks = await readJsonResponse(attendance, "Présences indisponibles.");
    const presence = new Map(marks.map(mark => [mark.uid, mark.present]));
    return data.map(player => ({ ...player, present: presence.get(player.id) }));
}

// ======================================
// 6. CREER UN EVENEMENT
// ======================================

export async function createEvent(values) {
    const payload = eventPayload(values);

    if (USE_MOCK === true) {
        await wait(400);

        const newEvent = {
            id: Date.now(),
            title: payload.title,
            sport: payload.sport,
            place: payload.location,
            startsAt: payload.date + "T" + payload.time,
            joined: 0,
            max: payload.maxParticipants,
            joinedByMe: false
        };

        MOCK_EVENTS.push(newEvent);

        return newEvent;
    }

    const response = await requestApi("/api/events", {
        method: "POST",
        headers: authHeaders(),
        body: JSON.stringify(payload)
    });

    const data = await readJsonResponse(response, "Impossible de créer l'événement.");

    return toEvent(data);
}

export async function waitList(id){
 const res=await requestApi('/api/events/'+id+'/wait',{method:'POST',headers:authHeaders()})
 await readJsonResponse(res,'Inscription impossible.')
 return fetchEvent(id)
}
function eventPayload(values) {
    return {
        title: values.title.trim(),
        sport: values.sport,
        date: values.date,
        time: values.time,
        location: values.place.trim(),
        maxParticipants: Number(values.maxParticipants)
    };
}

// ======================================
// 7. MODIFIER UN EVENEMENT
// ======================================

export async function updateEvent(id, values) {
    const response = await requestApi("/api/events/" + id, {
        method: "PUT",
        headers: authHeaders(),
        body: JSON.stringify(eventPayload(values))
    });

    const data = await readJsonResponse(response, "Impossible de modifier l'événement.");

    return toEvent(data);
}

// ======================================
// 8. ANNULER UN EVENEMENT
// ======================================

export async function cancelEvent(id) {
    const response = await requestApi("/api/events/" + id, {
        method: "DELETE",
        headers: authHeaders()
    });

    if (response.status === 204) {
        return;
    }

    await readJsonResponse(response, "Impossible d'annuler l'événement.");
}

// ======================================
// 9. REJOINDRE UN EVENEMENT
// ======================================

export async function joinEvent(id) {
    if (USE_MOCK === true) {
        await wait(300);

        let event = null;

        for (let i = 0; i < MOCK_EVENTS.length; i++) {
            if (MOCK_EVENTS[i].id === id) {
                event = MOCK_EVENTS[i];
            }
        }

        if (event === null) {
            throw new Error("Événement introuvable.");
        }

        if (event.joinedByMe === true) {
            throw new Error("Tu participes déjà à cet événement.");
        }

        if (event.joined >= event.max) {
            throw new Error("Cet événement est complet.");
        }

        event.joined = event.joined + 1;
        event.joinedByMe = true;

        return { ...event };
    }

    const response = await requestApi("/api/events/" + id + "/join", {
        method: "POST",
        headers: authHeaders()
    });

    const data = await readJsonResponse(response, "Impossible de rejoindre l'événement.");

    return toEvent(data);
}

// ======================================
// 10. QUITTER UN EVENEMENT
// ======================================

export async function leaveEvent(id) {
    if (USE_MOCK === true) {
        await wait(300);

        let event = null;

        for (let i = 0; i < MOCK_EVENTS.length; i++) {
            if (MOCK_EVENTS[i].id === id) {
                event = MOCK_EVENTS[i];
            }
        }

        if (event === null) {
            throw new Error("Événement introuvable.");
        }

        if (event.joinedByMe === false) {
            throw new Error("Tu ne participes pas à cet événement.");
        }

        event.joined = event.joined - 1;
        event.joinedByMe = false;

        return { ...event };
    }

    const response = await requestApi("/api/events/" + id + "/leave", {
        method: "POST",
        headers: authHeaders()
    });

    const data = await readJsonResponse(response, "Impossible de quitter l'événement.");

    return toEvent(data);
}

// ======================================
// 9. CHAT D'UN EVENEMENT
// ======================================

export async function fetchEventMessages(id) {
    const response = await requestApi("/api/events/" + id + "/messages", {
        headers: authHeaders()
    });

    const data = await readJsonResponse(response, "Impossible de charger les messages.");

    if (!Array.isArray(data)) {
        throw new Error("La liste des messages reçue est invalide.");
    }

    return data;
}

export async function postEventMessage(id, content) {
    const response = await requestApi("/api/events/" + id + "/messages", {
        method: "POST",
        headers: authHeaders(),
        body: JSON.stringify({ content })
    });

    return readJsonResponse(response, "Impossible d'envoyer le message.");
}

export async function fetchUnreadMessageCounts() {
    const response = await requestApi("/api/events/messages/unread", {
        headers: authHeaders()
    });

    const data = await readJsonResponse(response, "Impossible de charger les notifications.");

    if (!Array.isArray(data)) {
        throw new Error("Les notifications reçues sont invalides.");
    }

    return data.map(function(item) {
        if (
            item === null
            || typeof item !== "object"
            || !Number.isInteger(item.eventId)
            || !Number.isInteger(item.unreadCount)
            || item.unreadCount < 0
        ) {
            throw new Error("Une notification reçue est invalide.");
        }
        return item;
    });
}
