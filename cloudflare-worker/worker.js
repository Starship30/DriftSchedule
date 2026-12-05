/**
 * DriftSchedule Share & Long-Term Sync Relay (Cloudflare Workers + KV)
 *
 * Bind a KV Namespace named `SCHEDULE_KV` in Cloudflare Workers settings.
 *
 * One-time 6-char invite endpoints (24h TTL):
 *   POST /share          -> Stores schedule JSON (<= 200KB) for 24h, returns { code, expiresIn }
 *   GET  /share/:code    -> Returns raw schedule JSON, or 404 if missing/expired
 *
 * Long-term 8-char auto-sync endpoints (180-day sliding TTL):
 *   PUT    /sync/:syncId -> Requires X-Write-Token (bound on first write); stores JSON + updatedAt
 *   GET    /sync/:syncId -> Read-only pull; supports ?since=<ms> returning 304 Not Modified
 *   DELETE /sync/:syncId -> Requires matching X-Write-Token; deletes cloud record immediately
 */

const ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // Excludes 0/O/1/I
const CODE_LENGTH = 6;
const MAX_BYTES = 200 * 1024; // 200 KB
const SHARE_TTL_SECONDS = 86400; // 24 hours
const SYNC_TTL_SECONDS = 180 * 86400; // 180 days (auto-renewed on each PUT)
const CODE_REGEX = /^[A-HJ-NP-Z2-9]{6}$/;
const SYNC_ID_REGEX = /^[A-HJ-NP-Z2-9]{8}$/;

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, PUT, DELETE, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, X-Write-Token",
  "Access-Control-Expose-Headers": "X-Updated-At",
};

function jsonResponse(body, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...CORS_HEADERS,
      ...extraHeaders,
    },
  });
}

function generateCode(length = CODE_LENGTH) {
  const bytes = new Uint8Array(length);
  crypto.getRandomValues(bytes);
  let out = "";
  for (let i = 0; i < length; i++) {
    out += ALPHABET[bytes[i] % ALPHABET.length];
  }
  return out;
}

function validateSchedulePayload(rawText) {
  const byteLength = new TextEncoder().encode(rawText).byteLength;
  if (byteLength === 0 || byteLength > MAX_BYTES) {
    return { ok: false, status: 413, error: "Payload must be non-empty and <= 200KB" };
  }
  let parsed;
  try {
    parsed = JSON.parse(rawText);
  } catch (_) {
    return { ok: false, status: 400, error: "Invalid JSON body" };
  }
  if (!parsed || typeof parsed !== "object" || Array.isArray(parsed) || !Array.isArray(parsed.courses)) {
    return { ok: false, status: 400, error: "Invalid schedule JSON schema" };
  }
  return { ok: true, parsed };
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    if (!env || !env.SCHEDULE_KV) {
      return jsonResponse({ error: "KV namespace SCHEDULE_KV is not bound" }, 500);
    }

    const url = new URL(request.url);
    const pathname = url.pathname.replace(/\/+$/, "");

    // --- One-time 6-char share ---
    if (request.method === "POST" && pathname === "/share") {
      const rawText = await request.text();
      const check = validateSchedulePayload(rawText);
      if (!check.ok) return jsonResponse({ error: check.error }, check.status);

      let code = "";
      for (let attempt = 0; attempt < 5; attempt++) {
        const candidate = generateCode(CODE_LENGTH);
        const existing = await env.SCHEDULE_KV.get(candidate);
        if (existing === null) {
          code = candidate;
          break;
        }
      }
      if (!code) {
        return jsonResponse({ error: "Unable to allocate invite code, please retry" }, 503);
      }

      await env.SCHEDULE_KV.put(code, rawText, { expirationTtl: SHARE_TTL_SECONDS });
      return jsonResponse({ code, expiresIn: SHARE_TTL_SECONDS }, 200);
    }

    if (request.method === "GET" && pathname.startsWith("/share/")) {
      const code = pathname.slice("/share/".length).toUpperCase();
      if (!CODE_REGEX.test(code)) {
        return jsonResponse({ error: "Invalid 6-character code" }, 400);
      }
      const data = await env.SCHEDULE_KV.get(code);
      if (data === null) {
        return jsonResponse({ error: "Invite code not found or expired" }, 404);
      }
      return new Response(data, {
        status: 200,
        headers: {
          "Content-Type": "application/json; charset=utf-8",
          "Cache-Control": "no-store",
          ...CORS_HEADERS,
        },
      });
    }

    // --- Long-term 8-char auto-sync ---
    if (pathname.startsWith("/sync/")) {
      const syncId = pathname.slice("/sync/".length).toUpperCase();
      if (!SYNC_ID_REGEX.test(syncId)) {
        return jsonResponse({ error: "Invalid 8-character syncId" }, 400);
      }
      const kvKey = "sync:" + syncId;

      if (request.method === "PUT") {
        const writeToken = (request.headers.get("X-Write-Token") || "").trim();
        if (writeToken.length < 16 || writeToken.length > 128) {
          return jsonResponse({ error: "Missing or invalid X-Write-Token" }, 401);
        }
        const rawText = await request.text();
        const check = validateSchedulePayload(rawText);
        if (!check.ok) return jsonResponse({ error: check.error }, check.status);

        const existingRaw = await env.SCHEDULE_KV.get(kvKey);
        if (existingRaw !== null) {
          try {
            const existing = JSON.parse(existingRaw);
            if (existing.writeToken !== writeToken) {
              return jsonResponse({ error: "Forbidden: write token mismatch" }, 403);
            }
          } catch (_) {
            return jsonResponse({ error: "Forbidden: corrupted existing record" }, 403);
          }
        }

        const updatedAt = Date.now();
        const record = JSON.stringify({
          writeToken,
          updatedAt,
          schedule: rawText,
        });
        await env.SCHEDULE_KV.put(kvKey, record, { expirationTtl: SYNC_TTL_SECONDS });
        return jsonResponse({ syncId, updatedAt, expiresIn: SYNC_TTL_SECONDS }, 200);
      }

      if (request.method === "GET") {
        const existingRaw = await env.SCHEDULE_KV.get(kvKey);
        if (existingRaw === null) {
          return jsonResponse({ error: "Sync channel not found or stopped" }, 404);
        }
        let record;
        try {
          record = JSON.parse(existingRaw);
        } catch (_) {
          return jsonResponse({ error: "Corrupted sync record" }, 500);
        }
        const updatedAt = Number(record.updatedAt) || 0;
        const sinceParam = url.searchParams.get("since");
        if (sinceParam !== null && sinceParam !== "") {
          const sinceMs = Number(sinceParam);
          if (Number.isFinite(sinceMs) && sinceMs >= updatedAt && updatedAt > 0) {
            return new Response(null, {
              status: 304,
              headers: {
                "Cache-Control": "no-store",
                "X-Updated-At": String(updatedAt),
                ...CORS_HEADERS,
              },
            });
          }
        }
        return new Response(record.schedule, {
          status: 200,
          headers: {
            "Content-Type": "application/json; charset=utf-8",
            "Cache-Control": "no-store",
            "X-Updated-At": String(updatedAt),
            ...CORS_HEADERS,
          },
        });
      }

      if (request.method === "DELETE") {
        const writeToken = (request.headers.get("X-Write-Token") || "").trim();
        if (writeToken.length < 16 || writeToken.length > 128) {
          return jsonResponse({ error: "Missing or invalid X-Write-Token" }, 401);
        }
        const existingRaw = await env.SCHEDULE_KV.get(kvKey);
        if (existingRaw === null) {
          return jsonResponse({ deleted: true }, 200);
        }
        try {
          const existing = JSON.parse(existingRaw);
          if (existing.writeToken !== writeToken) {
            return jsonResponse({ error: "Forbidden: write token mismatch" }, 403);
          }
        } catch (_) {
          return jsonResponse({ error: "Forbidden" }, 403);
        }
        await env.SCHEDULE_KV.delete(kvKey);
        return jsonResponse({ deleted: true }, 200);
      }

      return jsonResponse({ error: "Method Not Allowed" }, 405);
    }

    return jsonResponse({ error: "Not Found" }, 404);
  },
};
