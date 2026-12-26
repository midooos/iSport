import assert from "node:assert/strict";
import test from "node:test";
import { requestProfilePhoto } from "../src/services/api.js";

function setup(t, respond) {
  const previous = Object.getOwnPropertyDescriptor(globalThis, "localStorage");
  Object.defineProperty(globalThis, "localStorage", {
    configurable: true, value: { getItem: () => "demo-session" },
  });
  t.after(() => {
    if (previous) Object.defineProperty(globalThis, "localStorage", previous);
    else delete globalThis.localStorage;
  });
  t.mock.method(globalThis, "fetch", async (path, options) => {
    assert.equal(path, "/api/users/me/photo");
    assert.equal(options.headers.Authorization, "Bearer demo-session");
    return respond(options);
  });
}

test("la photo est envoyée en multipart et le serveur renvoie un PNG", async t => {
  const file = new Blob(["test"], { type: "image/jpeg" });
  setup(t, ({ method, body, headers }) => {
    assert.equal(method, "PUT");
    assert.equal(headers["Content-Type"], undefined);
    assert.equal(body.get("photo").type, file.type);
    return new Response("pixels", { headers: { "Content-Type": "image/png" } });
  });
  const image = await requestProfilePhoto("PUT", { file });
  assert.equal(image.type, "image/png");
  assert.equal(await image.text(), "pixels");
});

test("un compte sans photo et une suppression renvoient null", async t => {
  setup(t, () => new Response(null, { status: 204 }));
  assert.equal(await requestProfilePhoto("GET"), null);
  assert.equal(await requestProfilePhoto("DELETE"), null);
});

test("refus de session, fichier trop lourd et réponse inattendue", async t => {
  const responses = [
    Response.json({ message: "Session expirée" }, { status: 401 }),
    new Response(null, { status: 413 }),
    new Response("<html/>"),
  ];
  setup(t, () => responses.shift());
  await assert.rejects(requestProfilePhoto("GET"), { status: 401 });
  await assert.rejects(requestProfilePhoto("PUT"), { status: 413 });
  await assert.rejects(requestProfilePhoto("GET"), /invalide/);
});
