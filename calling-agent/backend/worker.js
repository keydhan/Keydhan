const json = (data, status = 200) => new Response(JSON.stringify(data), {
  status, headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" }
});
const now = () => new Date().toISOString();
const id = () => crypto.randomUUID();

async function authorized(request, env) {
  const expected = env.APP_API_TOKEN;
  if (!expected) return false;
  const supplied = request.headers.get("authorization") || "";
  const token = supplied.startsWith("Bearer ") ? supplied.slice(7) : "";
  if (!token || token.length !== expected.length) return false;
  const a = new TextEncoder().encode(token), b = new TextEncoder().encode(expected);
  let diff = 0; for (let i = 0; i < a.length; i++) diff |= a[i] ^ b[i];
  return diff === 0;
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: {
      "access-control-allow-origin": "*", "access-control-allow-methods": "GET,POST,OPTIONS",
      "access-control-allow-headers": "authorization,content-type,x-provider-signature"
    }});
    if (url.pathname === "/health" && request.method === "GET") {
      return json({ ok: true, service: "keydhan-ai-calling", time: now(), providerConfigured: Boolean(env.TELEPHONY_PROVIDER && env.TELEPHONY_API_KEY) });
    }
    if (url.pathname === "/v1/provider/status" && request.method === "GET") {
      if (!(await authorized(request, env))) return json({ error: "unauthorized" }, 401);
      return json({
        providerConfigured: Boolean(env.TELEPHONY_PROVIDER && env.TELEPHONY_API_KEY),
        voiceConfigured: Boolean(env.VOICE_AGENT_URL && env.VOICE_AGENT_TOKEN),
        liveCallingEnabled: false,
        reason: "Provider adapter and real-time audio bridge must be configured and tested before enabling outbound calls."
      });
    }
    if (!url.pathname.startsWith("/v1/")) return json({ error: "not_found" }, 404);
    if (!(await authorized(request, env))) return json({ error: "unauthorized" }, 401);

    if (url.pathname === "/v1/ai-calls" && request.method === "POST") {
      let body;
      try { body = await request.json(); } catch { return json({ error: "invalid_json" }, 400); }
      const mobile = String(body.mobile || "").replace(/\\D/g, "");
      if (mobile.length < 10 || mobile.length > 15) return json({ error: "invalid_mobile" }, 400);
      if (body.consent !== true || !String(body.consentReference || "").trim()) {
        return json({ error: "documented_consent_required", message: "Only contact leads with documented consent." }, 422);
      }
      if (!env.TELEPHONY_PROVIDER || !env.TELEPHONY_API_KEY || !env.VOICE_AGENT_URL || !env.VOICE_AGENT_TOKEN) {
        return json({ error: "provider_not_configured", liveCallingEnabled: false }, 503);
      }
      // Deliberately fail closed until a provider-specific, signed call adapter and media bridge are installed.
      return json({ error: "provider_adapter_pending", liveCallingEnabled: false }, 503);
    }

    const match = url.pathname.match(/^\\/v1\\/ai-calls\\/([a-f0-9-]+)$/i);
    if (match && request.method === "GET") {
      const record = await env.AI_CALLS.get("call:" + match[1], "json");
      return record ? json(record) : json({ error: "call_not_found" }, 404);
    }
    if (url.pathname === "/v1/provider/webhook" && request.method === "POST") {
      if (!env.WEBHOOK_SECRET) return json({ error: "webhook_not_configured" }, 503);
      return json({ error: "provider_signature_adapter_pending" }, 501);
    }
    if (url.pathname === "/v1/ai-calls/daily-summary" && request.method === "GET") {
      const date = url.searchParams.get("date") || now().slice(0, 10);
      return json({ date, target: 25, attempts: 0, answered: 0, callbacks: 0, failed: 0, note: "Daily aggregation is enabled after provider webhook integration." });
    }
    return json({ error: "not_found" }, 404);
  }
};