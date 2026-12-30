import { Routes, Route, Link } from "react-router-dom";
import Layout from "./components/Layout.jsx";
import ProtectedRoute from "./components/ProtectedRoute.jsx";
import AuthProvider from "./context/AuthProvider.jsx";
import Dashboard from "./pages/Dashboard.jsx";
import CreateEvent from "./pages/CreateEvent.jsx";
import EventChat from "./pages/EventChat.jsx";
import EditEvent from "./pages/EditEvent.jsx";
import EventDetail from "./pages/EventDetail.jsx";
import Login from "./pages/Login.jsx";
import Profile from "./pages/Profile.jsx";
import EventHistory from "./pages/EventHistory.jsx";
import Assistant from "./pages/Assistant.jsx";
import Register from "./pages/Register.jsx";

import Players from './pro/Players'
import Venues from './pro/Venues'
import Admin from './pro/Admin'
function NotFound() {
  return (
    <>
      <h1>Page introuvable</h1>
      <p>Cette adresse n'existe pas. Retourne à la liste des événements.</p>
      <Link to="/">Voir les événements</Link>
    </>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <Routes>
        <Route element={<Layout />}>
          <Route index element={<Dashboard />} />
          <Route
            path="events/new"
            element={
              <ProtectedRoute>
                <CreateEvent />
              </ProtectedRoute>
            }
          />
          <Route
            path="events/:id/chat"
            element={
              <ProtectedRoute>
                <EventChat />
              </ProtectedRoute>
            }
          />
          <Route
            path="events/:id/edit"
            element={
              <ProtectedRoute>
                <EditEvent />
              </ProtectedRoute>
            }
          />
          <Route
            path="events/:id"
            element={
              <ProtectedRoute>
                <EventDetail />
              </ProtectedRoute>
            }
          />
          <Route path="register" element={<Register />} />
          <Route path="login" element={<Login />} />
          <Route path="assistant" element={<ProtectedRoute><Assistant /></ProtectedRoute>} />
          <Route
            path="profile"
            element={
              <ProtectedRoute>
                <Profile />
              </ProtectedRoute>
            }
          />
          <Route
            path="profile/history"
            element={
              <ProtectedRoute>
                <EventHistory />
              </ProtectedRoute>
            }
          />
          <Route path="/players" element={<ProtectedRoute><Players/></ProtectedRoute>}/>
          <Route path="/venues" element={<ProtectedRoute><Venues/></ProtectedRoute>}/>
          <Route path="/admin" element={<ProtectedRoute><Admin/></ProtectedRoute>}/>
          <Route path="*" element={<NotFound />} />
        </Route>
      </Routes>
    </AuthProvider>
  );
}
