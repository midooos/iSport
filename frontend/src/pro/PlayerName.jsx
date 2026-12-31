import { useRef, useState } from "react";
import { call } from "./api";
import { ProfileAvatar } from "../components/ProfilePhoto";

export default function PlayerName({ id, login, mine, compact }) {
  const dlg = useRef(null),
    seq = useRef(0);
  const [player, set] = useState(null);
  async function show() {
    const request = ++seq.current;
    set(null);
    dlg.current.showModal();
    try {
      const data = await call("players/" + id);
      if (seq.current === request) set(data);
    } catch (e) {
      if (seq.current === request) set({ error: e.message });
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
            <span aria-hidden="true">{login.slice(0, 1).toUpperCase()}</span>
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
              <h3>{player.login}</h3>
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
