import { useRef, useState } from "react";
import { Link } from "react-router-dom";
import { useNotifications } from "../context/useNotifications.js";
import { markAlertRead, markAllAlertsRead } from "../services/notifications.js";
import "./NotificationBell.css";

const dateFormat = new Intl.DateTimeFormat("fr-FR", {
  day: "numeric",
  month: "short",
  hour: "2-digit",
  minute: "2-digit",
});

export default function NotificationBell() {
  const { total, chats, unread, alerts, setOpen, refresh, error } =
    useNotifications();
  const dialog = useRef(null);
  const [saving, setSaving] = useState(false);
  const [failure, setFailure] = useState("");

  async function mark(id) {
    setSaving(true);
    setFailure("");
    try {
      if (id == null) await markAllAlertsRead(true);
      else await markAlertRead(id);
    } catch (e) {
      setFailure(e.message);
    } finally {
      setSaving(false);
      refresh();
    }
  }

  function show() {
    setFailure("");
    setOpen(true);
    dialog.current.showModal();
  }

  return (
    <>
      <button
        className="notice-bell"
        type="button"
        title="Notifications"
        aria-label={
          total ? "Notifications, " + total + " non lues" : "Notifications"
        }
        aria-haspopup="dialog"
        onClick={show}
      >
        <svg
          width="24"
          height="24"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="1.9"
          strokeLinecap="round"
          strokeLinejoin="round"
          aria-hidden="true"
        >
          <path d="M5.5 10a6.5 6.5 0 0 1 13 0c0 3.3.6 4.4 2 6.1.6.8.1 1.9-1 1.9h-15c-1.1 0-1.6-1.1-1-1.9 1.4-1.7 2-2.8 2-6.1ZM12 2v1.5M10 21a3 3 0 0 0 4 0" />
        </svg>
        {total > 0 && (
          <span aria-hidden="true">{total > 99 ? "99+" : total}</span>
        )}
      </button>
      <dialog
        ref={dialog}
        className="notice-panel"
        aria-labelledby="notice-title"
        onClose={() => setOpen(false)}
        onClick={(e) => {
          if (e.target === dialog.current) dialog.current.close();
        }}
      >
        <div className="notice-panel__header">
          <h2 id="notice-title">Notifications</h2>
          <button
            type="button"
            aria-label="Fermer les notifications"
            onClick={() => dialog.current.close()}
          >
            ×
          </button>
        </div>
        <div className="notice-panel__body">
          {(failure || error) && (
            <div role="alert">
              {failure || error}{" "}
              <button
                type="button"
                onClick={() => {
                  setFailure("");
                  refresh();
                }}
              >
                Actualiser
              </button>
            </div>
          )}
          {!error && !alerts && <p role="status">Chargement…</p>}
          {alerts && !error && !alerts.length && !chats.length && (
            <p>Aucune notification pour le moment.</p>
          )}
          {chats.length > 0 && (
            <section>
              <h3>Messages non lus</h3>
              {chats.map((chat) => (
                <Link
                  className="notice-item notice-item--new"
                  key={chat.eventId}
                  to={"/events/" + chat.eventId + "/chat"}
                  state={{ eventTitle: chat.eventTitle }}
                  onClick={() => dialog.current.close()}
                >
                  <strong>
                    {chat.eventTitle || "Rencontre n° " + chat.eventId}
                  </strong>
                  <span>
                    {chat.unreadCount}{" "}
                    {chat.unreadCount === 1
                      ? "nouveau message"
                      : "nouveaux messages"}{" "}
                    · Ouvrir le chat →
                  </span>
                </Link>
              ))}
            </section>
          )}
          {alerts?.length > 0 && (
            <section>
              <h3>Activité récente</h3>
              {unread > 0 && (
                <button type="button" disabled={saving} onClick={() => mark()}>
                  Marquer toutes les alertes comme lues
                </button>
              )}
              {alerts.map((item) => (
                <article
                  className={
                    "notice-item" + (item.read ? "" : " notice-item--new")
                  }
                  key={item.id}
                >
                  <div className="notice-meta">
                    <strong>
                      {
                        {
                          CANCELLED: "Rencontre annulée",
                          UPDATED: "Rencontre modifiée",
                          BOOKING: "Terrains",
                          SOCIAL: "Joueurs",
                          REPORT: "Administration",
                          INFO: "iSport",
                          MATCH: "Rencontre",
                        }[item.type]
                      }
                    </strong>
                    <time dateTime={item.createdAt}>
                      {dateFormat.format(new Date(item.createdAt))}
                    </time>
                  </div>
                  <p>{item.message}</p>
                  {item.type !== "CANCELLED" && item.type !== "INFO" && (
                    <Link
                      to={
                        item.eventId
                          ? "/events/" + item.eventId
                          : {
                              SOCIAL: "/players",
                              REPORT: "/admin",
                              BOOKING: "/venues",
                            }[item.type] || "/"
                      }
                      onClick={() => {
                        if (!item.read) mark(item.id);
                        dialog.current.close();
                      }}
                    >
                      Ouvrir →
                    </Link>
                  )}
                  {!item.read && (
                    <button
                      type="button"
                      disabled={saving}
                      onClick={() => mark(item.id)}
                    >
                      Marquer comme lue
                    </button>
                  )}
                </article>
              ))}
            </section>
          )}
        </div>
      </dialog>
    </>
  );
}
