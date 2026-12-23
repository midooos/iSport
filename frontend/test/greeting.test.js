import assert from "node:assert/strict";
import test from "node:test";
import { greeting } from "../src/utils/greeting.js";

test("la salutation change à 5 h et à 18 h locales", () => {
    for (const hour of [0, 4, 18, 23]) assert.equal(greeting(hour), "Bonsoir !");
    for (const hour of [5, 12, 17]) assert.equal(greeting(hour), "Bonjour !");
});

test("seul le pseudo du compte courant est affiché", () => {
    assert.equal(greeting(12, "  Amel "), "Bonjour Amel !");
    assert.equal(greeting(12, null), "Bonjour !");
    assert.equal(greeting(12, "Sami"), "Bonjour Sami !");
    assert.equal(greeting(20, "  "), "Bonsoir !");
    assert.equal(greeting(20, "user@example.org"), "Bonsoir !");
});
