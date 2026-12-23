/**
 * Telegram notifications gated by admin_settings toggles.
 */

export const DEFAULT_NOTIFICATION_SETTINGS = {
  report: true,
  feedback: true,
  crash_new: false,
  crash_regression: true,
  weekly: false,
  lyrics_submission: false,
  lyrics_request: false,
  worker_error: false,
  user_reply: true,
  account_reset: true,
  daily_digest: true,
  lyrics_auto_approve: false
};

export async function getSetting(db, key, fallback = null) {
  if (!db) return fallback;
  try {
    const row = await db.prepare(`SELECT value_json FROM admin_settings WHERE key = ?1 LIMIT 1`).bind(key).first();
    if (!row || row.value_json == null) return fallback;
    return JSON.parse(row.value_json);
  } catch {
    return fallback;
  }
}

export async function setSetting(db, key, value, now = Date.now()) {
  if (!db) return;
  await db.prepare(
    `INSERT INTO admin_settings (key, value_json, updated_ms)
     VALUES (?1, ?2, ?3)
     ON CONFLICT(key) DO UPDATE SET value_json = excluded.value_json, updated_ms = excluded.updated_ms`
  ).bind(key, JSON.stringify(value), now).run();
}

export async function getNotificationSettings(db) {
  const stored = await getSetting(db, "notifications", null);
  const autoApprove = await getSetting(db, "lyrics_auto_approve", false);
  return {
    ...DEFAULT_NOTIFICATION_SETTINGS,
    ...(stored && typeof stored === "object" ? stored : {}),
    lyrics_auto_approve: Boolean(autoApprove)
  };
}

export async function sendTelegram(env, text) {
  if (!env?.TELEGRAM_BOT_TOKEN || !env?.TELEGRAM_CHAT_ID) return false;
  const endpoint = `https://api.telegram.org/bot${env.TELEGRAM_BOT_TOKEN}/sendMessage`;
  try {
    const res = await fetch(endpoint, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        chat_id: env.TELEGRAM_CHAT_ID,
        text: String(text).slice(0, 3900),
        disable_web_page_preview: true
      })
    });
    return Boolean(res && res.ok);
  } catch {
    return false;
  }
}

export async function notify(env, db, kind, text) {
  if (!env?.TELEGRAM_BOT_TOKEN || !env?.TELEGRAM_CHAT_ID) return false;
  const settings = await getNotificationSettings(db);
  const enabled = Object.prototype.hasOwnProperty.call(settings, kind)
    ? Boolean(settings[kind])
    : Boolean(DEFAULT_NOTIFICATION_SETTINGS[kind]);
  if (!enabled) return false;
  return sendTelegram(env, text);
}
