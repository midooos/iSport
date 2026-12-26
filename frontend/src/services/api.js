
export const TOKEN_KEY = "isport_token";

function apiError(message, status) {
  const error = new Error(message);
  error.status = status;
  return error;
}

function statusMessage(status, fallbackMessage) {
  const messages = {
    400: "Les informations envoyées sont invalides. Vérifie les champs.",
    401: "Ta session a expiré. Reconnecte-toi.",
    404: "La ressource demandée est introuvable.",
    409: "Cette action est en conflit avec l'état actuel. Réessaie.",
  };

  return messages[status] || (status >= 500
    ? `Le serveur est indisponible (HTTP ${status}). Vérifie que le backend est démarré.`
    : fallbackMessage);
}

export async function requestApi(url, options) {
  try {
    return await fetch(url, options);
  } catch (error) {
    if (error instanceof TypeError) {
      throw apiError("Impossible de joindre le serveur. Vérifie que le backend est démarré.");
    }
    throw error;
  }
}

export async function readJsonResponse(response, fallbackMessage) {
  const text = await response.text();
  let data = null;

  if (text.trim()) {
    try {
      data = JSON.parse(text);
    } catch (error) {
      if (!(error instanceof SyntaxError)) throw error;
      const message = statusMessage(response.status, "La réponse du serveur est invalide.");
      throw apiError(message, response.status);
    }
  }

  if (!response.ok) {
    const message = typeof data?.message === "string" && data.message.trim()
      ? data.message
      : statusMessage(response.status, fallbackMessage);
    throw apiError(message, response.status);
  }

  if (data === null || typeof data !== "object") {
    throw apiError("La réponse du serveur est vide ou invalide.", response.status);
  }

  return data;
}

export async function getPublicEvents(sport, signal) {
  const query = sport ? "?" + new URLSearchParams({ sport }) : "";
  const response = await requestApi("/api/public/events" + query, { signal });
  return readJsonResponse(response, "Impossible de charger les rencontres.");
}

// Vérifier si le backend répond
export async function getHealth() {
  const response = await requestApi("/api/health");

  if (!response.ok) {
    throw new Error("Le back ne répond pas");
  }

  return response.json();
}

// Récupérer le token
export function getToken() {
  try {
    return localStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

// Enregistrer le token
export function setToken(token) {
  try {
    localStorage.setItem(TOKEN_KEY, token);
  } catch {
    // Le stockage peut être indisponible
  }
}

// Supprimer le token
export function clearToken() {
  try {
    localStorage.removeItem(TOKEN_KEY);
  } catch {
    // Le stockage peut être indisponible
  }
}

// Connexion
export async function login({ email, password }) {
  const response = await requestApi("/api/auth/login", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ email, password }),
  });

  return readJsonResponse(response, "Erreur lors de la connexion");
}

// Inscription
export async function register({ login, email, password, confirmPassword }) {
  const response = await requestApi("/api/auth/register", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ login, email, password, confirmPassword }),
  });

  return readJsonResponse(response, "Erreur lors de l'inscription");
}

// Récupérer le profil de l'utilisateur connecté
export async function getMe() {
  const response = await requestApi("/api/users/me", {
    method: "GET",
    headers: {
      Authorization: `Bearer ${getToken()}`,
    },
  });

  return readJsonResponse(response, "Impossible de récupérer le profil");
}

export async function requestProfilePhoto(method, { file, signal } = {}) {
  let body;
  if (file) {
    body = new FormData();
    body.append("photo", file);
  }
  const response = await requestApi("/api/users/me/photo", {
    method, body, signal, headers: { Authorization: `Bearer ${getToken()}` },
  });
  if (response.status === 204) return null;
  if (response.status === 413) {
    throw apiError("La photo ne doit pas dépasser 5 Mo.", 413);
  }
  if (!response.ok) {
    await readJsonResponse(response, "Impossible de traiter la photo.");
  }
  if (response.headers.get("Content-Type") !== "image/png") {
    throw apiError("La photo reçue est invalide.", response.status);
  }
  return response.blob();
}

export async function updateMe({ login, email }) {
  const response = await requestApi("/api/users/me", {
    method: "PUT",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${getToken()}`,
    },
    body: JSON.stringify({ login, email }),
  });

  return readJsonResponse(response, "Impossible de modifier le profil");
}

export async function changePassword({
  currentPassword,
  newPassword,
  confirmPassword,
}) {
  const response = await requestApi("/api/users/me/password", {
    method: "PUT",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${getToken()}`,
    },
    body: JSON.stringify({
      currentPassword,
      newPassword,
      confirmPassword,
    }),
  });

  if (response.ok && response.status === 204) {
    return;
  }

  await readJsonResponse(response, "Impossible de modifier le mot de passe");
}
