import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { ProfileAvatar } from "../components/ProfilePhoto";
import { fetchUpcomingEvents } from "../services/eventApi";
import { days, dateTime } from "./usePanel";
import { call, live } from "./api";
import "./player-card.css";

// Unit sphere in orthographic projection. Lighting stays fixed as the surface rotates.
function sphere(canvas, basket) {
  const ctx = canvas.getContext("2d");
  const size = canvas.width;
  const frame = ctx.createImageData(size, size);
  const points = [];
  for (let j = 0; j < size; j++)
    for (let i = 0; i < size; i++) {
      const x = ((i + 0.5) * 2) / size - 1,
        y = ((j + 0.5) * 2) / size - 1,
        r = x * x + y * y;
      if (r > 1) continue;
      const z = Math.sqrt(1 - r),
        light = Math.max(0, -0.48 * x - 0.7 * y + 0.52 * z);
      const grain = Math.sin(i * 12.9898 + j * 78.233) * 43758.5453;
      const shade =
        0.38 +
        0.68 * light +
        0.21 * Math.pow(1 - z, 3) +
        0.14 * (grain - Math.floor(grain) - 0.5);
      const shine =
        84 * Math.pow(Math.max(0, -0.34 * x - 0.51 * y + 0.79 * z), 16);
      points.push([
        4 * (j * size + i),
        x * 0.84 + y * 0.543,
        y * 0.84 - x * 0.543,
        z,
        shade,
        shine,
      ]);
    }
  const color = basket ? [255, 122, 36] : [252, 204, 42];
  const seam = basket ? [31, 25, 23] : [255, 255, 243];
  return (angle) => {
    const a = Math.cos(angle),
      b = Math.sin(angle),
      p = frame.data;
    for (const [k, x, y, z, shade, shine] of points) {
      const u = a * x + b * z,
        w = a * z - b * x;
      const gap = basket
        ? Math.min(
            Math.abs(u),
            Math.abs(y),
            Math.abs(0.46 * w * w + 0.64 * u * u - Math.abs(y)),
          )
        : Math.abs(0.77 * (u * u - w * w) - y);
      const width = basket ? 0.023 : 0.068;
      const blend = Math.max(0, Math.min(1, (width - gap) * 65 + 0.5));
      const edge = 1 - 0.33 * Math.max(0, 1 - 40 * Math.abs(gap - width));
      for (let c = 0; c < 3; c++)
        p[k + c] =
          ((1 - blend) * color[c] + blend * seam[c]) * edge * shade + shine;
      p[k + 3] = 255;
    }
    ctx.putImageData(frame, 0, 0);
  };
}

function SpinBall({ basket }) {
  const canvas = useRef(null);
  const spin = useRef(null);
  useEffect(() => {
    if (!canvas.current.getContext("2d")) return;
    const draw = sphere(canvas.current, basket);
    let frame,
      angle = 0.63;
    draw(angle);
    spin.current = () => {
      cancelAnimationFrame(frame);
      const from = angle;
      const start = performance.now();
      function step(now) {
        const t = Math.max(0, Math.min(1, (now - start) / 880));
        angle = from + 3.92 * (1 - (1 - t) ** 3);
        draw(angle);
        if (t < 1) frame = requestAnimationFrame(step);
      }
      if (window.matchMedia("(prefers-reduced-motion: reduce)").matches)
        draw((angle += 0.8));
      else frame = requestAnimationFrame(step);
    };
    return () => cancelAnimationFrame(frame);
  }, [basket]);
  return (
    <button
      type="button"
      className="passport-ball"
      aria-label="Faire tourner la balle"
      title="Faire tourner la balle"
      onClick={() => spin.current?.()}
    >
      <canvas width="272" height="272" ref={canvas} aria-hidden="true" />
      <span>
        Tourner{" "}
        <svg
          width="17"
          height="12"
          viewBox="0 0 22 14"
          fill="none"
          stroke="currentColor"
          strokeWidth="1.6"
          aria-hidden="true"
        >
          <path d="M6 2C-3 5 1 12 11 12S25 4 13 2m4-1-4 1 2 4" />
        </svg>
      </span>
    </button>
  );
}

export function PlayerCard({ user, edit, identity }) {
  const [prefs, show] = useState(null);
  useEffect(() => {
    let current = true,
      version = 0;
    function refresh() {
      const fetchId = ++version;
      call("settings")
        .then((data) => {
          if (current && fetchId === version) show(data);
        })
        .catch(() => {});
    }
    refresh();
    const stop = live((e) => {
      if (e?.kind === "prefs") refresh();
    });
    return () => {
      current = false;
      stop();
    };
  }, []);
  const availability = prefs?.days?.length
    ? [1, 2, 3, 4, 5, 6, 0]
        .filter((i) => prefs.days.includes(i))
        .map((i) => days[i])
        .join(" · ")
    : "Tous les jours";
  return (
    <>
      <header className="passport">
        <svg
          className="passport-court"
          viewBox="0 0 490 360"
          fill="none"
          stroke="currentColor"
          strokeWidth="2"
          aria-hidden="true"
        >
          <g transform="translate(258 160) rotate(-32) skewX(14)">
            <rect x="-158" y="-270" width="316" height="540" />
            <path d="M-125 -270v540M125 -270v540M-125 -160h250M-125 160h250M0 -160v320M-175 0h350" />
            <circle r="216" strokeDasharray="1 7" strokeWidth="5" />
          </g>
        </svg>
        <div className="passport-id">
          <div className="passport-top">
            <ProfileAvatar />
            <div>
              <small>
                {user.role === "admin"
                  ? "Administration"
                  : "Mon profil sportif"}
              </small>
              <h1>{user.login}</h1>
              {identity?.emailVerified && (
                <span className="passport-check">Adresse vérifiée</span>
              )}
            </div>
          </div>
          <div className="passport-tags">
            {[prefs?.sport || "Multisport", prefs?.level, prefs?.city]
              .filter(Boolean)
              .map((s, i) => (
                <span key={i}>{s}</span>
              ))}
          </div>
          {prefs?.bio && <p>{prefs.bio}</p>}
          <button className="passport-edit" type="button" onClick={edit}>
            Modifier mon profil sportif <span aria-hidden="true">↗</span>
          </button>
        </div>
        <SpinBall basket={prefs?.sport === "Basketball"} />
      </header>
      {prefs && (
        <div className="passport-strip">
          <div>
            <span>Mes disponibilités</span>
            <b>
              {availability} · dès {prefs.hour?.slice(0, 5)}
            </b>
          </div>
          <div>
            <span>Ma fiche dans Joueurs</span>
            <b>{prefs.visible ? "Visible par les membres" : "Masquée"}</b>
          </div>
        </div>
      )}
    </>
  );
}

export function NextMatch({ uid }) {
  const [match, set] = useState();
  useEffect(() => {
    let active = true;
    fetchUpcomingEvents()
      .then((rows) => {
        if (active)
          set(
            rows.find((row) => row.joinedByMe || row.organizerId === uid) ||
              null,
          );
      })
      .catch(() => {
        if (active) set(false);
      });
    return () => {
      active = false;
    };
  }, [uid]);
  if (match === undefined || match === false) return null;
  return (
    <Link className="next-match" to={match ? "/events/" + match.id : "/"}>
      <div>
        <small>{match ? "Ma prochaine rencontre" : "Mon agenda"}</small>
        <h2>{match ? match.title : "Envie de jouer cette semaine ?"}</h2>
        <span>
          {match
            ? dateTime(match.startsAt) + " · " + match.place
            : "Découvrir les rencontres à venir"}
        </span>
      </div>
      <b aria-hidden="true">↗</b>
    </Link>
  );
}
