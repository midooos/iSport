import { useSyncExternalStore } from "react";
import { greeting } from "../utils/greeting.js";

function localHour() {
    return new Date().getHours();
}

function subscribe(refresh) {
    window.addEventListener("focus", refresh);
    window.addEventListener("pageshow", refresh);
    document.addEventListener("visibilitychange", refresh);
    return () => {
        window.removeEventListener("focus", refresh);
        window.removeEventListener("pageshow", refresh);
        document.removeEventListener("visibilitychange", refresh);
    };
}

export default function Welcome({ login }) {
    const hour = useSyncExternalStore(subscribe, localHour, localHour);
    return greeting(hour, login);
}
