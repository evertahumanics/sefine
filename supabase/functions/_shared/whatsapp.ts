// WhatsApp provider abstraction (Deno, Edge Function).
//
// Two adapters map to the same interface: Meta (Cloud API) and Fonnte.
// Config + the encrypted token live in platform_wa_config (super admin editable);
// getWaConfig() reads/decrypts it. To add a provider: implement WaProvider and
// register it in PROVIDERS below.

export type WaProviderName = "meta" | "fonnte";

export type Inbound = {
  from: string; // E.164 without +, normalized to 62… (matches whatsapp_links)
  messageId: string;
  text: string | null;
};

/** Decrypted, ready-to-use provider config. */
export type WaResolvedConfig = {
  provider: WaProviderName;
  token: string; // decrypted primary token
  config: Record<string, unknown>; // provider-specific (phone_number_id, app_secret, verify_token, device, webhook_secret)
};

export interface WaProvider {
  name: WaProviderName;
  /** Authenticate an inbound request. Meta: HMAC SHA-256. Fonnte: shared secret in ?k=. */
  verifyInbound(raw: string, headers: Headers, url: URL, cfg: WaResolvedConfig): Promise<boolean>;
  parseInbound(payload: unknown): Inbound | null;
  send(to: string, body: string, cfg: WaResolvedConfig): Promise<boolean>;
}

// ----- helpers -----

/** Normalize a raw phone number to 62… (strip non-digits, 0→62, ensure 62 prefix). */
export function normalizePhone(raw: string): string {
  let d = (raw ?? "").replace(/[^\d]/g, "");
  if (d.startsWith("0")) d = "62" + d.slice(1);
  if (d && !d.startsWith("62")) d = "62" + d;
  return d;
}

// =========================================================================
// Meta — WhatsApp Cloud API
// =========================================================================

const GRAPH_VERSION = "v21.0";

export const metaWaProvider: WaProvider = {
  name: "meta",

  async verifyInbound(raw, headers, _url, cfg) {
    const secret = String(cfg.config.app_secret ?? "");
    const sigHeader = headers.get("X-Hub-Signature-256");
    if (!secret || !sigHeader) return false;
    const expected = sigHeader.startsWith("sha256=") ? sigHeader.slice(7) : sigHeader;
    const key = await crypto.subtle.importKey(
      "raw",
      new TextEncoder().encode(secret),
      { name: "HMAC", hash: "SHA-256" },
      false,
      ["sign"],
    );
    const sig = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(raw));
    const hex = [...new Uint8Array(sig)].map((b) => b.toString(16).padStart(2, "0")).join("");
    return hex === expected;
  },

  parseInbound(payload) {
    // deno-lint-ignore no-explicit-any
    const value = (payload as any)?.entry?.[0]?.changes?.[0]?.value;
    const msg = value?.messages?.[0];
    if (!msg) return null;
    let text: string | null = null;
    if (msg.type === "text") text = msg.text?.body ?? null;
    else if (msg.type === "button") text = msg.button?.text ?? null;
    else if (msg.type === "interactive") {
      text = msg.interactive?.button_reply?.id ?? msg.interactive?.list_reply?.title ?? null;
    }
    // Meta already sends E.164 without +.
    return { from: String(msg.from), messageId: String(msg.id), text };
  },

  async send(to, body, cfg) {
    const token = cfg.token;
    const phoneId = String(cfg.config.phone_number_id ?? "");
    if (!token || !phoneId) {
      console.error("meta.send: missing token / phone_number_id");
      return false;
    }
    try {
      const res = await fetch(
        `https://graph.facebook.com/${GRAPH_VERSION}/${phoneId}/messages`,
        {
          method: "POST",
          headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
          body: JSON.stringify({ messaging_product: "whatsapp", to, type: "text", text: { body } }),
        },
      );
      if (!res.ok) {
        console.error("meta.send failed", res.status, await res.text());
        return false;
      }
      return true;
    } catch (e) {
      console.error("meta.send error", e);
      return false;
    }
  },
};

// =========================================================================
// Fonnte — Indonesian WA gateway
// =========================================================================

export const fonnteWaProvider: WaProvider = {
  name: "fonnte",

  async verifyInbound(_raw, _headers, url, cfg) {
    // Fonnte does not sign webhooks. Validate via a shared secret appended to
    // the webhook URL (?k=…), configured by the super admin.
    const secret = String(cfg.config.webhook_secret ?? "");
    if (!secret) return false;
    const provided = url.searchParams.get("k") ?? "";
    // constant-time-ish compare
    if (provided.length !== secret.length) return false;
    let diff = 0;
    for (let i = 0; i < secret.length; i++) diff |= provided.charCodeAt(i) ^ secret.charCodeAt(i);
    return diff === 0;
  },

  parseInbound(payload) {
    // Fonnte webhook: { device, sender, message, text?, name?, … }
    // deno-lint-ignore no-explicit-any
    const p = payload as any ?? {};
    const sender = p.sender;
    const message = p.message ?? p.text ?? null;
    if (!sender) return null;
    const from = normalizePhone(String(sender));
    // Fonnte exposes no message id/timestamp → bucket by minute so provider
    // retries (within seconds) dedupe, while a genuine repeat minutes apart is
    // re-processed instead of silently dropped.
    const bucket = Math.floor(Date.now() / 60_000);
    const messageId = `fonnte:${from}:${bucket}:${String(message ?? "").slice(0, 200)}`;
    return { from, messageId, text: message ? String(message) : null };
  },

  async send(to, body, cfg) {
    const token = cfg.token;
    if (!token) {
      console.error("fonnte.send: missing token");
      return false;
    }
    try {
      // Fonnte expects multipart/form-data (per docs). FormData makes fetch set
      // the Content-Type automatically — a plain string body with no Content-Type
      // is rejected as "invalid/empty body value".
      const form = new FormData();
      form.append("target", to);
      form.append("message", body);
      form.append("countryCode", "62"); // target is already 62… → left untouched
      const res = await fetch("https://api.fonnte.com/send", {
        method: "POST",
        headers: { Authorization: token }, // no "Bearer" per Fonnte docs
        body: form,
      });
      if (!res.ok) {
        console.error("fonnte.send failed", res.status, await res.text());
        return false;
      }
      const data = await res.json().catch(() => ({}));
      if (data?.status === false) {
        console.error("fonnte.send rejected", data?.reason);
        return false;
      }
      return true;
    } catch (e) {
      console.error("fonnte.send error", e);
      return false;
    }
  },
};

// =========================================================================
// Factory
// =========================================================================

const PROVIDERS: Record<WaProviderName, WaProvider> = {
  meta: metaWaProvider,
  fonnte: fonnteWaProvider,
};

export function getWaProvider(name: WaProviderName): WaProvider {
  return PROVIDERS[name] ?? PROVIDERS.fonnte;
}

/** Reads + decrypts the platform WhatsApp config (service role only). */
export async function getWaConfig(
  // deno-lint-ignore no-explicit-any
  supabase: any,
): Promise<WaResolvedConfig | null> {
  const { data: cfg } = await supabase
    .from("platform_wa_config")
    .select("provider,config")
    .eq("id", 1)
    .maybeSingle();
  if (!cfg) return null;

  const { data: token } = await supabase.rpc("decrypt_platform_wa_token");
  if (!token) return null;

  return {
    provider: cfg.provider as WaProviderName,
    token: String(token),
    config: (cfg.config ?? {}) as Record<string, unknown>,
  };
}
