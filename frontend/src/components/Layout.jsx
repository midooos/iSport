

import { Outlet } from "react-router-dom";
import Navbar from "./Navbar.jsx";
import AssistantChat from "./assistant/AssistantChat.jsx";
import { useAuth } from "../context/useAuth.js";

function Layout() {
    const { user } = useAuth();

    return (
        <div>

            <a className="skip-link" href="#contenu">
                Aller au contenu
            </a>

            <Navbar />

            <main id="contenu" className="page">
                <Outlet />
            </main>
            {user && <AssistantChat key={user.id} />}

        </div>
    );
}

export default Layout;

