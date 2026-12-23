import { createClient } from "jsr:@supabase/supabase-js@2";
import {
  buildFcmData,
  clampVeryHigh,
  decideAlert,
  type AlertLevel,
} from "./logic.ts";

interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
  token_uri?: string;
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

function constantTimeEqual(left: string, right: string): boolean {
  const a = new TextEncoder().encode(left);
  const b = new TextEncoder().encode(right);
  let diff = a.length ^ b.length;
  const max = Math.max(a.length, b.length);
  for (let i = 0; i < max; i++) {
    diff |= (a[i] ?? 0) ^ (b[i] ?? 0);
  }
  return diff === 0;
}

function base64Url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function pemToDer(pem: string): Uint8Array {
  const clean = pem.replace(/\\n/g, "\n").replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g, "");
  const binary = atob(clean);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

async function accessToken(account: ServiceAccount): Promise<string> {
  const nowSeconds = Math.floor(Date.now() / 1000);
  const header = base64Url(new TextEncoder().encode(JSON.stringify({ alg: "RS256", typ: "JWT" })));
  const claims = base64Url(new TextEncoder().encode(JSON.stringify({
    iss: account.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: account.token_uri ?? "https://oauth2.googleapis.com/token",
    iat: nowSeconds,
    exp: nowSeconds + 3600,
  })));
  const unsigned = `${header}.${claims}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToDer(account.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(unsigned),
  );
  const assertion = `${unsigned}.${base64Url(new Uint8Array(signature))}`;
  const response = await fetch(account.token_uri ?? "https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  if (!response.ok) throw new Error("fcm_auth_failed");
  const data = await response.json() as { access_token?: string };
  if (!data.access_token) throw new Error("fcm_auth_failed");
  return data.access_token;
}

async function sendFcm(
  token: string,
  account: ServiceAccount,
  bearer: string,
  data: Record<string, string>,
  level: AlertLevel,
): Promise<{ ok: boolean; unregistered: boolean }> {
  const response = await fetch(
    `https://fcm.googleapis.com/v1/projects/${account.project_id}/messages:send`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${bearer}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        message: {
          token,
          data,
          android: {
            priority: "high",
            ttl: "300s",
            // The app builds generic lock-screen text from level; no glucose value is sent.
            collapse_key: `glyvia_alert_${level}`,
          },
        },
      }),
    },
  );
  if (response.ok) return { ok: true, unregistered: false };
  const body = await response.text();
  return { ok: false, unregistered: body.includes("UNREGISTERED") };
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return jsonResponse({ error: "method_not_allowed" }, 405);

  const expectedSecret = Deno.env.get("WEBHOOK_SECRET") ?? "";
  const providedSecret = req.headers.get("x-webhook-secret") ?? "";
  if (!expectedSecret || !constantTimeEqual(providedSecret, expectedSecret)) {
    return jsonResponse({ error: "unauthorized" }, 401);
  }

  const accountJson = Deno.env.get("FCM_SERVICE_ACCOUNT") ?? "";
  if (!accountJson) return jsonResponse({ error: "not_configured" }, 500);
  let account: ServiceAccount;
  try {
    account = JSON.parse(accountJson) as ServiceAccount;
    if (!account.project_id || !account.client_email || !account.private_key) {
      return jsonResponse({ error: "not_configured" }, 500);
    }
  } catch (_) {
    return jsonResponse({ error: "not_configured" }, 500);
  }

  let payload: { type?: string; table?: string; record?: Record<string, unknown> };
  try {
    payload = await req.json();
  } catch (_) {
    return jsonResponse({ error: "invalid_json" }, 400);
  }
  if (payload.type && payload.type !== "INSERT") {
    return jsonResponse({ status: "skipped", reason: "not_insert" });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  if (!supabaseUrl || !serviceRoleKey) return jsonResponse({ error: "not_configured" }, 500);
  const db = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const now = Date.now();
  const record = payload.record;
  const ownerId = record && typeof record.owner_id === "string" ? record.owner_id : null;
  if (!ownerId) return jsonResponse({ status: "skipped", reason: "invalid_record" });

  const settings = await db
    .from("alert_settings")
    .select("very_high")
    .eq("owner_id", ownerId)
    .maybeSingle();
  if (settings.error) return jsonResponse({ error: "settings_failed" }, 500);
  const veryHigh = clampVeryHigh(settings.data?.very_high);

  const decision = decideAlert(payload.table, record, veryHigh, now);
  if (decision.skip) return jsonResponse({ status: "skipped", reason: decision.reason });

  const share = await db
    .from("shares")
    .select("viewer_id")
    .eq("owner_id", ownerId)
    .eq("status", "active")
    .is("revoked_at", null)
    .maybeSingle();
  if (share.error) return jsonResponse({ error: "share_failed" }, 500);
  const viewerId = share.data?.viewer_id as string | undefined;
  if (!viewerId) return jsonResponse({ status: "skipped", reason: "no_active_viewer" });

  const tokensResult = await db
    .from("device_tokens")
    .select("fcm_token")
    .eq("user_id", viewerId);
  if (tokensResult.error) return jsonResponse({ error: "tokens_failed" }, 500);
  const tokens = (tokensResult.data ?? [])
    .map((row) => row.fcm_token as string | null)
    .filter((value): value is string => typeof value === "string" && value.length > 0);
  if (tokens.length === 0) return jsonResponse({ status: "skipped", reason: "no_tokens" });

  const claim = await db.from("alert_deliveries").insert({
    id: crypto.randomUUID(),
    owner_id: ownerId,
    reading_id: decision.readingId,
    reading_kind: decision.readingKind,
    level: decision.level,
    sent_at: now,
  });
  if (claim.error) {
    if (claim.error.code === "23505") return jsonResponse({ status: "skipped", reason: "duplicate" });
    return jsonResponse({ error: "claim_failed" }, 500);
  }

  let bearer: string;
  try {
    bearer = await accessToken(account);
  } catch (_) {
    return jsonResponse({ error: "fcm_auth_failed" }, 500);
  }

  const data = buildFcmData(decision);
  let sent = 0;
  let failed = 0;
  for (const token of tokens) {
    try {
      const result = await sendFcm(token, account, bearer, data, decision.level);
      if (result.ok) {
        sent++;
      } else {
        failed++;
        if (result.unregistered) {
          await db.from("device_tokens").delete().eq("user_id", viewerId).eq("fcm_token", token);
        }
      }
    } catch (_) {
      failed++;
    }
  }
  return jsonResponse({ status: "processed", sent, failed });
});
