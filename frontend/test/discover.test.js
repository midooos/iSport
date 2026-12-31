import test from "node:test";
import assert from "node:assert/strict";
import { filterGames } from "../src/pro/discover.js";
const games = [
  {
    id: 1,
    startsAt: "2027-01-02T18:00",
    sport: "Football",
    place: "Ariana",
    title: "Équipe du soir",
    joined: 8,
    max: 10,
    organizerId: 3,
  },
  {
    id: 2,
    startsAt: "2027-01-03T09:00",
    sport: "Tennis",
    place: "La Marsa",
    joined: 2,
    max: 2,
    joinedByMe: true,
  },
  {
    id: 3,
    startsAt: "2027-01-04T18:00",
    sport: "Running",
    place: "Tunis",
    joined: 0,
    max: 10,
  },
];
const ids = (f, opt = {}) =>
  filterGames(games, f, {
    now: new Date(2027, 0, 2),
    uid: 3,
    saved: [3],
    ...opt,
  }).map((x) => x.id);
test("sports, lieu, accents et synonymes", () => {
  assert.deepEqual(ids({ q: "aRIana  foot equipe" }), [1]);
  assert.deepEqual(ids({ q: "course" }), [3]);
  assert.deepEqual(ids({ sports: ["Football", "Tennis"], open: true }), [1]);
  assert.deepEqual(ids({ sports: ["Football", "Tennis"] }), [1, 2]);
});
test("dates relatives y compris le dimanche et les heures limites", () => {
  assert.deepEqual(ids({ day: "weekend" }), [1, 2]);
  assert.deepEqual(ids({ day: "weekend" }, { now: new Date(2027, 0, 3) }), [2]);
  assert.deepEqual(ids({ day: "tomorrow" }), [2]);
  assert.deepEqual(ids({ day: "2027-01-02", after: "18:01" }), []);
  assert.deepEqual(ids({ day: "today", after: "18:00" }), [1]);
});
test("agenda, favoris et disponibilités sont distincts", () => {
  assert.deepEqual(ids({ scope: "agenda" }), [1, 2]);
  assert.deepEqual(ids({ scope: "favoris" }), [3]);
  assert.deepEqual(
    ids(
      { scope: "profil" },
      { prefs: { days: [6], city: "ariana", hour: "18:00" } },
    ),
    [1],
  );
  assert.deepEqual(
    ids({ scope: "profil" }, { prefs: { days: [0], sport: "Football" } }),
    [],
  );
});
