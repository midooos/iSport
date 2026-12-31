import { useRef, useState } from "react";
import { call } from "./api";
import { ProfileAvatar } from "../components/ProfilePhoto";

function Portrait({ login, photo }) {
  return photo ? (
    <img
      className="player-portrait"
      src={"data:image/jpeg;base64," + photo}
      alt=""
    />
  ) : (
    <span aria-hidden="true">{Array.from(login)[0]?.toUpperCase() || "?"}</span>
  );
}

export default function PlayerName({
  id,
  login,
  mine,
  compact,
  portrait,
  onPortrait,
}) {
  const dlg = useRef(null),
    seq = useRef(0);
  const [player, set] = useState(null);
  async function show() {
    const request = ++seq.current;
    set(null);
    dlg.current.showModal();
    try {
      const data = await call("players/" + id);
      if (seq.current === request) {
        onPortrait?.(id, data.portrait);
        set(data);
      }
    } catch (e) {
      if (seq.current === request) {
        if (e.status === 404) onPortrait?.(id, null);
        set({
          error:
            e.status === 404
              ? "Fiche indisponible. Chaque membre choisit de partager ou non son profil sportif."
              : e.message,
        });
      }
    }
  }
  return (
    <>
      <button
        type="button"
        className="roster-link"
        aria-haspopup="dialog"
        onClick={show}
      >
        {!compact &&
          (mine ? (
            <ProfileAvatar />
          ) : (
            <Portrait login={login} photo={portrait} />
          ))}
        {mine ? "Vous" : login}
      </button>
      <dialog
        ref={dlg}
        aria-label="Profil du joueur"
        className="player-preview"
        onClose={() => {
          seq.current++;
          set(null);
        }}
        onClick={(e) => {
          if (e.target === dlg.current) dlg.current.close();
        }}
      >
        <div>
          <small>PROFIL SPORTIF</small>
          {!player ? (
            <p role="status">Chargement…</p>
          ) : player.error ? (
            <p role="alert">{player.error}</p>
          ) : (
            <>
              <div className="player-identity">
                <Portrait login={player.login} photo={player.portrait} />
                <h3>{player.login}</h3>
              </div>
              <p>
                {[player.sport || "Multisport", player.level, player.city]
                  .filter(Boolean)
                  .join(" · ")}
              </p>
              {player.bio && <p>{player.bio}</p>}
              {!!player.days?.length && (
                <p>
                  {player.days
                    .map(
                      (i) =>
                        ["Dim", "Lun", "Mar", "Mer", "Jeu", "Ven", "Sam"][i],
                    )
                    .join(" · ")}{" "}
                  dès {player.hour}
                </p>
              )}
              {player.attendance && (
                <p>
                  Présences signalées · {player.attendance.attended} sur{" "}
                  {player.attendance.total}
                </p>
              )}
            </>
          )}
          <button type="button" onClick={() => dlg.current.close()}>
            Fermer
          </button>
        </div>
      </dialog>
    </>
  );
}
