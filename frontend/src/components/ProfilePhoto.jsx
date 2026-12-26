import { createContext, useContext, useEffect, useRef, useState } from "react";
import { useAuth } from "../context/useAuth.js";
import { requestProfilePhoto } from "../services/api.js";
import Button from "./Button.jsx";

const PhotoContext = createContext(null);

// Une instance par session. La photo n'est jamais stockée dans localStorage.
export function ProfilePhotoProvider({ active, children }) {
  const [image, setImage] = useState(null);
  const [pending, setPending] = useState(active);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!active) return;
    const controller = new AbortController();
    const { signal } = controller;
    requestProfilePhoto("GET", { signal })
      .then(blob => { if (!signal.aborted) setImage(blob); })
      .catch(reason => { if (!signal.aborted) setError(reason.message); })
      .finally(() => { if (!signal.aborted) setPending(false); });
    return () => controller.abort();
  }, [active]);

  async function save(file) {
    setPending(true);
    setError("");
    try {
      setImage(await requestProfilePhoto(file ? "PUT" : "DELETE", { file }));
    } catch (reason) {
      setError(reason.message);
      throw reason;
    } finally {
      setPending(false);
    }
  }

  return (
    <PhotoContext.Provider value={{ image, pending, error, setError, save }}>
      <div>{children}</div>
    </PhotoContext.Provider>
  );
}

export function ProfileAvatar() {
  const { user } = useAuth();
  const { image } = useContext(PhotoContext);
  const photo = useRef(null);
  useEffect(() => {
    if (!image) return;
    const url = URL.createObjectURL(image);
    photo.current.src = url;
    return () => URL.revokeObjectURL(url);
  }, [image]);
  return image ? (
    <img className="profile__avatar" ref={photo} alt="" />
  ) : (
    <span className="profile__avatar" aria-hidden="true">
      {Array.from(user.login)[0]?.toUpperCase()}
    </span>
  );
}

export function PhotoEditor({ onUnauthorized }) {
  const { image, pending, error, setError, save } = useContext(PhotoContext);
  const [notice, setNotice] = useState("");
  const input = useRef(null);

  async function change(file) {
    setNotice("");
    if (file && !["image/jpeg", "image/png"].includes(file.type)) {
      setError("Choisis une image JPEG ou PNG.");
      return;
    }
    if (file && file.size > 5 * 1024 * 1024) {
      setError("La photo ne doit pas dépasser 5 Mo.");
      return;
    }
    try {
      await save(file);
      setNotice(file ? "Photo de profil enregistrée." : "Photo de profil supprimée.");
    } catch (reason) {
      onUnauthorized(reason);
    }
  }

  return (
    <section className="profile__photo" aria-labelledby="photo-title">
      <h3 id="photo-title">Photo de profil</h3>
      <p>JPEG ou PNG, 5 Mo maximum. La photo sera recadrée au centre.</p>
      <input ref={input} type="file" accept="image/jpeg,image/png" hidden
        aria-label="Choisir une photo de profil"
        onChange={event => {
          const file = event.target.files?.[0];
          event.target.value = "";
          if (file) change(file);
        }} />
      <div className="profile__photo-actions">
        <Button disabled={pending} onClick={() => input.current.click()}>
          {image ? "Changer la photo" : "Ajouter une photo"}
        </Button>
        {image && (
          <Button variant="secondary" disabled={pending} onClick={() => change(null)}>
            Supprimer la photo
          </Button>
        )}
      </div>
      {error && <p role="alert" className="field__error">{error}</p>}
      <p role="status">{pending ? "Chargement…" : notice}</p>
    </section>
  );
}
