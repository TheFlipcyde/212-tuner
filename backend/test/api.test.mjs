import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import test from "node:test";
import { start } from "../server.mjs";

process.env.TRAINING_ADMIN_TOKEN = "test-admin";
process.env.NODE_ENV = "test";

const server = await start(0);
const port = server.address().port;
const base = `http://127.0.0.1:${port}`;

test.after(() => server.close());

async function call(path, { method = "GET", headers = {}, body } = {}) {
  const response = await fetch(base + path, { method, headers, body });
  const text = await response.text();
  let json = null;
  try { json = JSON.parse(text); } catch { json = text; }
  return { status: response.status, json, text };
}

test("health is public and contributions need install credentials", async () => {
  const health = await call("/health");
  assert.equal(health.status, 200);
  const denied = await call("/v1/contributions");
  assert.equal(denied.status, 401);
});

test("slot upload, list, export, and delete by install id", async () => {
  const installId = randomUUID();
  const secret = randomUUID();
  const headers = {
    "x-install-id": installId,
    "x-install-secret": secret,
    "content-type": "application/json",
  };
  const wav = Buffer.alloc(64, 1);
  const slot = await call("/v1/slots", {
    method: "POST",
    headers,
    body: JSON.stringify({
      kind: "audio",
      bytes: wav.length,
      clientId: "c1",
      metadata: {
        durationSec: 8,
        estimatedRpm: 1810,
        stabilityScore: 90,
        stabilityLabel: "Steady",
        userLabel: "idle smooth",
        screwType: "UNKNOWN",
        jet: "#36",
        mods: "exhaust",
        altitudeBucket: "3000-4999",
      },
    }),
  });
  assert.equal(slot.status, 200);
  const uploaded = await call(`/v1/slots/${slot.json.slotId}`, {
    method: "PUT",
    headers: { ...headers, "content-type": "audio/wav" },
    body: wav,
  });
  assert.equal(uploaded.status, 200);

  const image = Buffer.from([0xff, 0xd8, 0xff, 0xd9]);
  const imageSlot = await call("/v1/slots", {
    method: "POST",
    headers,
    body: JSON.stringify({
      kind: "image",
      bytes: image.length,
      metadata: { width: 100, height: 50, marks: [{ name: "idle_speed", x: 0.5, y: 0.4 }] },
    }),
  });
  assert.equal(imageSlot.status, 200);
  const imagePut = await call(`/v1/slots/${imageSlot.json.slotId}`, {
    method: "PUT",
    headers: { ...headers, "content-type": "image/jpeg" },
    body: image,
  });
  assert.equal(imagePut.status, 200);

  const listed = await call("/v1/contributions", { headers });
  assert.equal(listed.json.items.length, 2);

  const tooBig = await call("/v1/slots", {
    method: "POST",
    headers,
    body: JSON.stringify({ kind: "audio", bytes: 9_000_000, metadata: {} }),
  });
  assert.equal(tooBig.status, 400);

  const exportDenied = await call("/v1/export/audio");
  assert.equal(exportDenied.status, 401);
  const csv = await call("/v1/export/audio", { headers: { authorization: "Bearer test-admin" } });
  assert.equal(csv.status, 200);
  assert.match(csv.text, /idle smooth/);
  const coco = await call("/v1/export/coco", { headers: { authorization: "Bearer test-admin" } });
  assert.equal(coco.json.annotations.length, 1);

  const deleted = await call(`/v1/installs/${installId}`, { method: "DELETE", headers });
  assert.equal(deleted.status, 200);
  const after = await call("/v1/contributions", { headers });
  assert.equal(after.status, 403);
});
