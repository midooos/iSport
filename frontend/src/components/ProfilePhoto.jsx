import { createContext, useContext, useEffect, useRef, useState } from "react";
import { useAuth } from "../context/useAuth.js";
import { requestProfilePhoto } from "../services/api.js";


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
    <div className="photo-pencil">
      <button type="button" disabled={pending} aria-label="Changer la photo" title="JPEG ou PNG, 5 Mo maximum" onClick={()=>input.current.click()}>
        <ProfileAvatar/>
        <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2"><path d="M5 7h2l2-3h6l2 3h3a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2Z"/><circle cx="12" cy="13" r="4"/></svg>
      </button>
      <input ref={input} type="file" accept="image/jpeg,image/png" hidden
        aria-label="Choisir une photo de profil"
        onChange={event => {
          const file = event.target.files?.[0];
          event.target.value = "";
          if (file) change(file);
        }} />
      {image&&<button type="button" disabled={pending} onClick={()=>{if(window.confirm("Supprimer ta photo de profil ?")) change(null)}}>Supprimer la photo</button>}
      {error&&<span role="alert">{error}</span>}
      <span role="status">{pending?"Chargement…":notice}</span>
    </div>
  );
}
