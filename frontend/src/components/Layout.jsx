

import { Outlet, useMatch } from "react-router-dom";
import PublicHome from "../pages/PublicHome.jsx";
import AuthLayout from "./AuthLayout.jsx";
import Navbar from "./Navbar.jsx";
import AssistantChat from "./assistant/AssistantChat.jsx";
import { useAuth } from "../context/useAuth.js";

function Layout() {
    const { user } = useAuth();
    const home = useMatch("/");
    const login = useMatch("/login");
    const register = useMatch("/register");

    if (home && !user) return <PublicHome />;
    if (!user && (login || register)) return <AuthLayout />;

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

