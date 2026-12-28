

import { Outlet, useMatch } from "react-router-dom";
import PublicHome from "../pages/PublicHome.jsx";
import AuthLayout from "./AuthLayout.jsx";
import Navbar from "./Navbar.jsx";
import NotificationProvider from "../context/NotificationProvider.jsx";
import { ProfilePhotoProvider } from "./ProfilePhoto.jsx";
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
        <ProfilePhotoProvider key={user?.id} active={Boolean(user)}>

            <a className="skip-link" href="#contenu">
                Aller au contenu
            </a>

            <NotificationProvider>
                <Navbar />

                <main id="contenu" className="page">
                    <Outlet />
                </main>
            </NotificationProvider>
            {user && <AssistantChat key={user.id} />}

        </ProfilePhotoProvider>
    );
}

export default Layout;

