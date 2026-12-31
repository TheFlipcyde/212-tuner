import { createHash, randomUUID, timingSafeEqual } from "node:crypto";
import { createServer } from "node:http";
import { readFile } from "node:fs/promises";
import { sql } from "./src/db.mjs";

const PORT = Number(process.env.PORT || 8787);
const MAX_AUDIO = 1_500_000;
const MAX_IMAGE = 2_500_000;
const MAX_META = 16_000;
const ipHits = new Map();
const installHits = new Map();

function hashSecret(secret) {
  return createHash("sha256").update(secret).digest("hex");
}

function safeEqual(a, b) {
  const left = Buffer.from(a);
  const right = Buffer.from(b);
  return left.length === right.length && timingSafeEqual(left, right);
}

function rateOk(map, key, limit, windowMs) {
  const now = Date.now();
  const hits = (map.get(key) || []).filter((t) => now - t < windowMs);
  if (hits.length >= limit) {
    map.set(key, hits);
    return false;
  }
  hits.push(now);
  map.set(key, hits);
  return true;
}

function json(res, code, body) {
  const text = JSON.stringify(body);
  res.writeHead(code, { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" });
  res.end(text);
}

async function readBody(req, limit) {
  const chunks = [];
  let size = 0;
  for await (const chunk of req) {
    size += chunk.length;
    if (size > limit) {
      const error = new Error("too large");
      error.status = 413;
      throw error;
    }
    chunks.push(chunk);
  }
  return Buffer.concat(chunks);
}

function installHeaders(req) {
  const installId = String(req.headers["x-install-id"] || "");
  const secret = String(req.headers["x-install-secret"] || "");
  if (!/^[0-9a-f-]{36}$/i.test(installId) || secret.length < 16) return null;
  return { installId, secret };
}

async function ensureInstall(installId, secret) {
  const rows = await sql("select secret_hash, deleted_at from installs where install_id = $1", [installId]);
  const digest = hashSecret(secret);
  if (rows.length === 0) {
    await sql("insert into installs (install_id, secret_hash) values ($1, $2)", [installId, digest]);
    return true;
  }
  if (rows[0].deleted_at) return false;
  return safeEqual(rows[0].secret_hash, digest);
}

function adminOk(req) {
  const token = process.env.TRAINING_ADMIN_TOKEN?.trim() || "";
  if (!token) return false;
  const header = String(req.headers.authorization || "");
  return header === `Bearer ${token}`;
}

function csv(value) {
  const text = String(value ?? "");
  return /[",\n]/.test(text) ? `"${text.replaceAll('"', '""')}"` : text;
}

async function handle(req, res) {
  const url = new URL(req.url || "/", "http://localhost");
  const ip = req.socket.remoteAddress || "unknown";
  if (!rateOk(ipHits, ip, 60, 60_000)) return json(res, 429, { error: "rate limited" });

  if (req.method === "GET" && (url.pathname === "/" || url.pathname === "/index.html")) {
    const html = await readFile(new URL("./public/index.html", import.meta.url));
    res.writeHead(200, { "content-type": "text/html; charset=utf-8" });
    res.end(html);
    return;
  }
  if (req.method === "GET" && url.pathname === "/health") {
    return json(res, 200, { ok: true, service: "212-tuner-training" });
  }

  if (url.pathname.startsWith("/v1/export/")) {
    if (!adminOk(req)) return json(res, 401, { error: "admin token required" });
    const rows = await sql(
      "select slot_id, install_id, kind, metadata, payload from slots where completed_at is not null and install_id in (select install_id from installs where deleted_at is null)",
    );
    if (url.pathname === "/v1/export/audio" || url.pathname === "/v1/export/audio.csv") {
      const header = "clip_id,install_id,duration_sec,estimated_rpm,stability_score,stability_label,user_label,tach_rpm,screw_type,jet,mods,altitude_bucket,file";
      const lines = [header];
      for (const row of rows.filter((r) => r.kind === "audio")) {
        const m = row.metadata || {};
        lines.push([
          row.slot_id, row.install_id, m.durationSec, m.estimatedRpm, m.stabilityScore, m.stabilityLabel,
          m.userLabel, m.tachRpm, m.screwType, m.jet, m.mods, m.altitudeBucket, `${row.slot_id}.wav`,
        ].map(csv).join(","));
      }
      res.writeHead(200, { "content-type": "text/csv; charset=utf-8" });
      res.end(lines.join("\n"));
      return;
    }
    if (url.pathname === "/v1/export/audio.json") {
      return json(res, 200, rows.filter((r) => r.kind === "audio").map((row) => ({
        clip_id: row.slot_id,
        install_id: row.install_id,
        file: `${row.slot_id}.wav`,
        ...(row.metadata || {}),
      })));
    }
    if (url.pathname === "/v1/export/coco") {
      const images = [];
      const annotations = [];
      let annId = 1;
      let imageId = 1;
      const categories = [
        { id: 1, name: "idle_speed", keypoints: ["center"], skeleton: [] },
        { id: 2, name: "mixture", keypoints: ["center"], skeleton: [] },
        { id: 3, name: "bowl", keypoints: ["center"], skeleton: [] },
      ];
      for (const row of rows.filter((r) => r.kind === "image")) {
        const m = row.metadata || {};
        const width = Number(m.width || 0);
        const height = Number(m.height || 0);
        images.push({ id: imageId, file_name: `${row.slot_id}.jpg`, width, height });
        for (const mark of m.marks || []) {
          const cat = categories.find((c) => c.name === mark.name)?.id || 1;
          const x = Number(mark.x) * width;
          const y = Number(mark.y) * height;
          const box = 24;
          annotations.push({
            id: annId++,
            image_id: imageId,
            category_id: cat,
            bbox: [x - box, y - box, box * 2, box * 2],
            keypoints: [x, y, 2],
            num_keypoints: 1,
            iscrowd: 0,
            area: box * box * 4,
          });
        }
        imageId++;
      }
      return json(res, 200, { images, annotations, categories });
    }
    const fileMatch = url.pathname.match(/^\/v1\/export\/file\/([0-9a-f-]{36})$/i);
    if (fileMatch) {
      const found = rows.find((r) => r.slot_id === fileMatch[1]);
      if (!found?.payload) return json(res, 404, { error: "not found" });
      res.writeHead(200, { "content-type": found.kind === "image" ? "image/jpeg" : "audio/wav" });
      res.end(Buffer.from(found.payload));
      return;
    }
    return json(res, 404, { error: "not found" });
  }

  const auth = installHeaders(req);
  if (!auth) return json(res, 401, { error: "install credentials required" });
  if (!rateOk(installHits, auth.installId, 40, 60 * 60_000)) return json(res, 429, { error: "install rate limited" });
  if (!(await ensureInstall(auth.installId, auth.secret))) return json(res, 403, { error: "install rejected" });

  if (req.method === "POST" && url.pathname === "/v1/slots") {
    const raw = await readBody(req, MAX_META);
    const body = JSON.parse(raw.toString("utf8") || "{}");
    const kind = body.kind === "image" ? "image" : body.kind === "audio" ? "audio" : null;
    const bytes = Number(body.bytes || 0);
    const max = kind === "image" ? MAX_IMAGE : MAX_AUDIO;
    if (!kind || !Number.isFinite(bytes) || bytes <= 0 || bytes > max) return json(res, 400, { error: "invalid slot" });
    const stored = await sql(
      "select coalesce(sum(bytes),0)::int as total from slots where install_id = $1 and completed_at is not null",
      [auth.installId],
    );
    if ((stored[0]?.total || 0) + bytes > 80_000_000) return json(res, 413, { error: "install storage cap" });
    const slotId = randomUUID();
    await sql(
      "insert into slots (slot_id, install_id, client_id, kind, bytes, metadata) values ($1,$2,$3,$4,$5,$6::jsonb)",
      [slotId, auth.installId, String(body.clientId || ""), kind, bytes, JSON.stringify(body.metadata || {})],
    );
    return json(res, 200, { slotId, uploadPath: `/v1/slots/${slotId}` });
  }

  const putMatch = url.pathname.match(/^\/v1\/slots\/([0-9a-f-]{36})$/i);
  if (req.method === "PUT" && putMatch) {
    const rows = await sql("select * from slots where slot_id = $1 and install_id = $2", [putMatch[1], auth.installId]);
    if (rows.length === 0) return json(res, 404, { error: "slot not found" });
    const slot = rows[0];
    const max = slot.kind === "image" ? MAX_IMAGE : MAX_AUDIO;
    const payload = await readBody(req, max);
    if (payload.length === 0 || payload.length > slot.bytes + 1024) return json(res, 400, { error: "payload size mismatch" });
    await sql("update slots set payload = $1, completed_at = now(), bytes = $2 where slot_id = $3", [payload, payload.length, slot.slot_id]);
    return json(res, 200, { remoteId: slot.slot_id });
  }

  if (req.method === "GET" && url.pathname === "/v1/contributions") {
    const rows = await sql(
      "select slot_id, kind, bytes, metadata, created_at, completed_at from slots where install_id = $1 order by created_at desc",
      [auth.installId],
    );
    return json(res, 200, { items: rows });
  }

  const delMatch = url.pathname.match(/^\/v1\/installs\/([0-9a-f-]{36})$/i);
  if (req.method === "DELETE" && delMatch) {
    if (delMatch[1] !== auth.installId) return json(res, 403, { error: "install mismatch" });
    await sql("delete from slots where install_id = $1", [auth.installId]);
    await sql("update installs set deleted_at = now() where install_id = $1", [auth.installId]);
    return json(res, 200, { deleted: true });
  }

  return json(res, 404, { error: "not found" });
}

export function start(port = PORT) {
  const server = createServer((req, res) => {
    handle(req, res).catch((error) => {
      const status = error.status || 500;
      json(res, status, { error: status === 500 ? "server error" : error.message });
    });
  });
  return new Promise((resolve) => server.listen(port, "0.0.0.0", () => resolve(server)));
}

if (import.meta.url === `file://${process.argv[1]}`) {
  await start();
  console.log(`training intake on ${PORT}`);
}
