import {
  MAX_BODY_REPORT,
  TTL_30_DAYS,
  field,
  json,
  parseBody,
  sanitizeMultiline,
  sha256Hex
} from "./lib/http.js";
import { ensureD1Schema } from "./db/schema.js";
import { notify, sendTelegram } from "./lib/telegram.js";

/**
 * Extracts a stable top stack frame for crash grouping, stripping line numbers and lambda suffixes.
 */
export function extractTopFrame(stackTrace) {
  const lines = String(stackTrace || "")
    .split("\n")
    .map((l) => l.trim())
    .filter(Boolean);
  const appLine = lines.find((l) => l.includes("com.yasinjahantigh"));
  const chosen = appLine || lines.find((l) => /^at\s+/i.test(l)) || lines[0] || "";
  return chosen
    .replace(/^at\s+/i, "")
    .replace(/:\d+(?=\)|$)/g, "")
    .replace(/\$lambda\$\d+/g, "$lambda")
    .replace(/\$\$ExternalSyntheticLambda\d+/g, "$$Lambda")
    .replace(/\$\d+/g, "$")
    .trim()
    .slice(0, 200);
}

export async function computeCrashFingerprint(exceptionType, stackTrace) {
  const topFrame = extractTopFrame(stackTrace);
  const normEx = String(exceptionType || "UnknownException").trim().slice(0, 120);
  const hash = await sha256Hex(`${normEx}|${topFrame}`);
  return { fingerprint: hash.slice(0, 16), topFrame };
}

export async function submitCrash(request, env) {
  const { data, error } = await parseBody(request, MAX_BODY_REPORT);
  if (error) return error;

  const nowMs = Date.now();
  const entry = {
    type: "crash",
    at: new Date(nowMs).toISOString(),
    installId: field(data.installId, 64),
    version: field(data.version, 24),
    code: Number.isFinite(Number(data.code)) ? Math.trunc(Number(data.code)) : 0,
    channel: field(data.channel, 24) || "github",
    exceptionType: field(data.exceptionType, 120),
    message: sanitizeMultiline(data.message, 600),
    stackTrace: sanitizeMultiline(data.stackTrace, 6000),
    recentLogs: sanitizeMultiline(data.recentLogs, 6000),
    androidVersion: field(data.androidVersion, 24),
    abi: field(data.abi, 24)
  };
  if (!entry.exceptionType && !entry.stackTrace) return json({ error: "missing crash data" }, 400);

  if (env.DB) {
    await ensureD1Schema(env.DB);
    const { fingerprint, topFrame } = await computeCrashFingerprint(entry.exceptionType, entry.stackTrace);
    const installHash = entry.installId ? (await sha256Hex(entry.installId)).slice(0, 24) : "anon";
    const sampleJson = JSON.stringify({
      at: entry.at,
      version: entry.version,
      code: entry.code,
      channel: entry.channel,
      exceptionType: entry.exceptionType,
      message: entry.message,
      stackTrace: entry.stackTrace,
      recentLogs: entry.recentLogs,
      androidVersion: entry.androidVersion,
      abi: entry.abi
    });

    const existing = await env.DB.prepare(
      `SELECT fingerprint, status, fixed_at_code, count FROM crash_groups WHERE fingerprint = ?1 LIMIT 1`
    ).bind(fingerprint).first();

    let isNew = false;
    let regressed = false;

    if (!existing) {
      isNew = true;
      await env.DB.prepare(
        `INSERT INTO crash_groups (
           fingerprint, exception_type, message, top_frame, channel,
           first_version, last_version, last_code, count, install_count,
           first_seen_ms, last_seen_ms, status, note, fixed_at_code, sample_json
         ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?6, ?7, 1, 1, ?8, ?8, 'new', '', 0, ?9)`
      ).bind(
        fingerprint,
        entry.exceptionType,
        entry.message,
        topFrame,
        entry.channel,
        entry.version,
        entry.code,
        nowMs,
        sampleJson
      ).run();
    } else {
      let nextStatus = existing.status;
      if (existing.status === "fixed" && entry.code > (Number(existing.fixed_at_code) || 0)) {
        nextStatus = "regressed";
        regressed = true;
      }
      await env.DB.prepare(
        `UPDATE crash_groups SET
           message = CASE WHEN ?2 != '' THEN ?2 ELSE message END,
           top_frame = CASE WHEN ?3 != '' THEN ?3 ELSE top_frame END,
           channel = CASE WHEN ?4 != '' THEN ?4 ELSE channel END,
           last_version = CASE WHEN ?5 != '' THEN ?5 ELSE last_version END,
           last_code = MAX(last_code, ?6),
           count = count + 1,
           last_seen_ms = ?7,
           status = ?8,
           sample_json = ?9
         WHERE fingerprint = ?1`
      ).bind(
        fingerprint,
        entry.message,
        topFrame,
        entry.channel,
        entry.version,
        entry.code,
        nowMs,
        nextStatus,
        sampleJson
      ).run();
    }

    await env.DB.prepare(
      `INSERT OR IGNORE INTO crash_group_installs (fingerprint, install_hash) VALUES (?1, ?2)`
    ).bind(fingerprint, installHash).run();
    const countRow = await env.DB.prepare(
      `SELECT COUNT(*) AS cnt FROM crash_group_installs WHERE fingerprint = ?1`
    ).bind(fingerprint).first();
    await env.DB.prepare(
      `UPDATE crash_groups SET install_count = ?1 WHERE fingerprint = ?2`
    ).bind(Number(countRow?.cnt) || 1, fingerprint).run();

    if (regressed) {
      const tgText = [
        `Crash Regression (${entry.channel} v${entry.version})`,
        `Group: ${fingerprint}`,
        `Exception: ${entry.exceptionType}`,
        topFrame ? `Frame: ${topFrame}` : "",
        entry.message ? `Message: ${entry.message.slice(0, 260)}` : ""
      ].filter(Boolean).join("\n");
      await notify(env, env.DB, "crash_regression", tgText);
    } else if (isNew) {
      const tgText = [
        `New Crash Group (${entry.channel} v${entry.version})`,
        `Group: ${fingerprint}`,
        `Exception: ${entry.exceptionType}`,
        topFrame ? `Frame: ${topFrame}` : "",
        entry.message ? `Message: ${entry.message.slice(0, 260)}` : ""
      ].filter(Boolean).join("\n");
      await notify(env, env.DB, "crash_new", tgText);
    }

    return json({ ok: true, id: fingerprint });
  }

  // Fallback when DB is not bound
  const key = `crash:${nowMs}:${crypto.randomUUID().slice(0, 8)}`;
  await env.INSTALLS.put(key, JSON.stringify(entry), {
    expirationTtl: TTL_30_DAYS,
    metadata: {
      at: entry.at,
      version: entry.version,
      channel: entry.channel,
      exceptionType: entry.exceptionType,
      message: entry.message.slice(0, 140)
    }
  });
  return json({ ok: true, id: key });
}

export async function submitReport(request, env) {
  const { data, error } = await parseBody(request, MAX_BODY_REPORT);
  if (error) return error;

  const description = sanitizeMultiline(data.description, 2500);
  if (!description) return json({ error: "missing description" }, 400);

  const nowMs = Date.now();
  const entry = {
    type: "report",
    at: new Date(nowMs).toISOString(),
    installId: field(data.installId, 64),
    version: field(data.version, 24),
    code: Number.isFinite(Number(data.code)) ? Math.trunc(Number(data.code)) : 0,
    channel: field(data.channel, 24) || "github",
    device: field(data.device, 64),
    androidVersion: field(data.androidVersion, 24),
    category: field(data.category, 48) || "bug",
    description,
    contact: field(data.contact, 120),
    deviceSnapshot: sanitizeMultiline(data.deviceSnapshot, 4000),
    recentLogs: sanitizeMultiline(data.recentLogs, 8000)
  };

  const tgText = [
    `🫨 Shake Bug Report (${entry.channel} v${entry.version})`,
    `Category: ${entry.category}`,
    entry.device || entry.androidVersion ? `Device: ${entry.device || "?"} | Android ${entry.androidVersion || "?"}` : "",
    entry.contact ? `Contact: ${entry.contact}` : "",
    `\n${description.slice(0, 1200)}`,
    entry.deviceSnapshot ? `\nState:\n${entry.deviceSnapshot.slice(0, 1500)}` : "",
    entry.recentLogs ? `\nRecent logs (tail):\n${entry.recentLogs.slice(-800)}` : ""
  ].filter(Boolean).join("\n");

  if (env.DB) {
    await ensureD1Schema(env.DB);
    const installHash = entry.installId ? (await sha256Hex(entry.installId)).slice(0, 24) : "";
    const res = await env.DB.prepare(
      `INSERT INTO reports (
         kind, created_ms, install_hash, version, code, channel,
         device, android_version, category, body, contact, device_snapshot, recent_logs,
         status, note, updated_ms
       ) VALUES ('report', ?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, 'new', '', ?1)`
    ).bind(
      nowMs,
      installHash,
      entry.version,
      entry.code,
      entry.channel,
      entry.device,
      entry.androidVersion,
      entry.category,
      entry.description,
      entry.contact,
      entry.deviceSnapshot,
      entry.recentLogs
    ).run();
    await notify(env, env.DB, "report", tgText);
    return json({ ok: true, id: `report:${res?.meta?.last_row_id || nowMs}` });
  }

  const key = `report:${nowMs}:${crypto.randomUUID().slice(0, 8)}`;
  await env.INSTALLS.put(key, JSON.stringify(entry), {
    expirationTtl: TTL_30_DAYS,
    metadata: {
      at: entry.at,
      version: entry.version,
      channel: entry.channel,
      category: entry.category,
      summary: description.slice(0, 140)
    }
  });
  await sendTelegram(env, tgText);
  return json({ ok: true, id: key });
}

export async function submitFeedback(request, env) {
  const { data, error } = await parseBody(request, 8192);
  if (error) return error;

  const text = sanitizeMultiline(data.text, 2500);
  if (!text) return json({ error: "missing feedback text" }, 400);

  const nowMs = Date.now();
  const entry = {
    type: "feedback",
    at: new Date(nowMs).toISOString(),
    installId: field(data.installId, 64),
    version: field(data.version, 24),
    code: Number.isFinite(Number(data.code)) ? Math.trunc(Number(data.code)) : 0,
    channel: field(data.channel, 24) || "github",
    category: field(data.category, 48) || "suggestion",
    text,
    contact: field(data.contact, 120)
  };

  const tgText = [
    `💡 User Suggestion (${entry.channel} v${entry.version})`,
    `Topic: ${entry.category}`,
    entry.contact ? `Contact: ${entry.contact}` : "",
    `\n${text.slice(0, 1800)}`
  ].filter(Boolean).join("\n");

  if (env.DB) {
    await ensureD1Schema(env.DB);
    const installHash = entry.installId ? (await sha256Hex(entry.installId)).slice(0, 24) : "";
    const res = await env.DB.prepare(
      `INSERT INTO reports (
         kind, created_ms, install_hash, version, code, channel,
         device, android_version, category, body, contact, device_snapshot, recent_logs,
         status, note, updated_ms
       ) VALUES ('feedback', ?1, ?2, ?3, ?4, ?5, '', '', ?6, ?7, ?8, '', '', 'new', '', ?1)`
    ).bind(
      nowMs,
      installHash,
      entry.version,
      entry.code,
      entry.channel,
      entry.category,
      entry.text,
      entry.contact
    ).run();
    await notify(env, env.DB, "feedback", tgText);
    return json({ ok: true, id: `feedback:${res?.meta?.last_row_id || nowMs}` });
  }

  const key = `feedback:${nowMs}:${crypto.randomUUID().slice(0, 8)}`;
  await env.INSTALLS.put(key, JSON.stringify(entry), {
    expirationTtl: TTL_30_DAYS,
    metadata: {
      at: entry.at,
      version: entry.version,
      channel: entry.channel,
      category: entry.category,
      summary: text.slice(0, 140)
    }
  });
  await sendTelegram(env, tgText);
  return json({ ok: true, id: key });
}

export async function logWorkerError(env, route, method, status, message, stack = "") {
  if (!env?.DB) return;
  try {
    await ensureD1Schema(env.DB);
    await env.DB.prepare(
      `INSERT INTO worker_errors (created_ms, route, method, status, message, stack)
       VALUES (?1, ?2, ?3, ?4, ?5, ?6)`
    ).bind(
      Date.now(),
      String(route || "").slice(0, 200),
      String(method || "").slice(0, 12),
      Number(status) || 500,
      String(message || "").slice(0, 1000),
      String(stack || "").slice(0, 4000)
    ).run();
    await notify(env, env.DB, "worker_error", `Worker Error ${status} ${method} ${route}\n${String(message || "").slice(0, 300)}`);
  } catch {
    // Never fail response because error logging failed
  }
}
