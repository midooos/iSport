import { getToken } from "../services/api.js";

export async function upload(path, file) {
  if (
    !file ||
    file.size > 5242880 ||
    !["image/png", "image/jpeg", "image/webp"].includes(file.type)
  )
    throw Error("Choisis une image de 5 Mo maximum.");
  const image = await createImageBitmap(file);
  const canvas = document.createElement("canvas");
  const venue = path.startsWith("venues/");
  const width = (canvas.width = venue ? 480 : 350),
    height = (canvas.height = venue ? 270 : 350);
  const scale = Math.max(width / image.width, height / image.height);
  canvas
    .getContext("2d")
    .drawImage(
      image,
      (width - image.width * scale) / 2,
      (height - image.height * scale) / 2,
      image.width * scale,
      image.height * scale,
    );
  image.close();
  const blob = await new Promise((resolve) =>
    canvas.toBlob(resolve, "image/jpeg", 0.78),
  );
  if (!blob || blob.size > 120000)
    throw Error("Cette photo est trop lourde. Choisis une image plus petite.");
  const body = new FormData();
  body.append("photo", blob, "terrain.jpg");
  return fetch("/api/" + path, {
    method: "PUT",
    headers: { Authorization: "Bearer " + getToken() },
    body,
  });
}
