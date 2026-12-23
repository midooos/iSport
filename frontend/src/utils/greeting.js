export function greeting(hour, login) {
    const word = hour >= 5 && hour < 18 ? "Bonjour" : "Bonsoir";
    const name = typeof login === "string" ? login.trim() : "";
    return name && !name.includes("@") ? `${word} ${name} !` : `${word} !`;
}
