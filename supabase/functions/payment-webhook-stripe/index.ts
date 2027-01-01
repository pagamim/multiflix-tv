// MultiFlix DEV Stripe webhook: verifies the signature and fulfils the pending payment.
// Deploy with verify_jwt disabled (Stripe cannot send a Supabase JWT).
// Secret required: STRIPE_WEBHOOK_SECRET (whsec_...).
import { createClient } from "jsr:@supabase/supabase-js@2";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL")!;
const SERVICE = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const WEBHOOK_SECRET = Deno.env.get("STRIPE_WEBHOOK_SECRET") ?? "";
const TOLERANCE_SECONDS = 300;

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
}

function timingSafeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function hmacHex(secret: string, payload: string): Promise<string> {
  const key = await crypto.subtle.importKey(
    "raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"],
  );
  const sig = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(payload));
  return [...new Uint8Array(sig)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function sha256Hex(text: string): Promise<string> {
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(d)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function verifyStripeSig(header: string, body: string): Promise<boolean> {
  if (!WEBHOOK_SECRET || !header) return false;
  const parts = header.split(",").map((p) => p.trim().split("="));
  const t = parts.find((p) => p[0] === "t")?.[1] ?? "";
  const v1s = parts.filter((p) => p[0] === "v1").map((p) => p[1] ?? "");
  if (!t || !v1s.length) return false;
  const ts = Number(t);
  if (!Number.isFinite(ts) || Math.abs(Math.floor(Date.now() / 1000) - ts) > TOLERANCE_SECONDS) return false;
  const expected = await hmacHex(WEBHOOK_SECRET, `${t}.${body}`);
  return v1s.some((v) => timingSafeEqual(v, expected));
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method" }, 405);
  const raw = await req.text();
  const sig = req.headers.get("stripe-signature") ?? "";
  if (!(await verifyStripeSig(sig, raw))) return json({ error: "invalid_signature" }, 400);

  let event: any;
  try { event = JSON.parse(raw); } catch { return json({ error: "bad_json" }, 400); }
  const type = String(event?.type ?? "");
  const obj = event?.data?.object ?? {};
  const admin = createClient(SUPABASE_URL, SERVICE, { auth: { persistSession: false } });

  // Idempotency: claim the event id once.
  const { data: fresh, error: claimErr } = await admin.rpc("webhook_event_claim", {
    p_psp: "stripe", p_event_id: String(event?.id ?? ""), p_payload_hash: await sha256Hex(raw),
  });
  if (claimErr) return json({ error: claimErr.message }, 500);
  if (!fresh) return json({ received: true, duplicate: true });

  try {
    if (type === "checkout.session.completed" || type === "checkout.session.async_payment_succeeded") {
      if (obj.payment_status && obj.payment_status !== "paid" && obj.payment_status !== "no_payment_required") {
        return json({ received: true, ignored: obj.payment_status });
      }
      const paymentId = String(obj.metadata?.payment_id ?? obj.client_reference_id ?? "");
      if (!/^[0-9a-f-]{36}$/i.test(paymentId)) return json({ received: true, ignored: "no_payment_id" });
      const amountTotal = typeof obj.amount_total === "number" ? obj.amount_total : null;
      const { data: pay } = await admin.from("payments").select("id,amount_cents,currency,status").eq("id", paymentId).maybeSingle();
      if (!pay) return json({ received: true, ignored: "payment_not_found" });
      if (amountTotal !== null && amountTotal !== pay.amount_cents) {
        console.error("amount_mismatch", paymentId, amountTotal, pay.amount_cents);
        return json({ error: "amount_mismatch" }, 409);
      }
      if (String(obj.currency ?? "").toLowerCase() !== String(pay.currency).toLowerCase()) {
        console.error("currency_mismatch", paymentId, obj.currency, pay.currency);
        return json({ error: "currency_mismatch" }, 409);
      }
      const { data: res, error } = await admin.rpc("payment_fulfill", {
        p_payment_id: paymentId, p_tx_hash: null, p_psp_id: String(obj.id ?? ""), p_crypto_amount: null,
      });
      if (error) return json({ error: error.message }, 500);
      return json({ received: true, fulfilled: res });
    }
    if (type === "checkout.session.expired") {
      const paymentId = String(obj.metadata?.payment_id ?? obj.client_reference_id ?? "");
      if (/^[0-9a-f-]{36}$/i.test(paymentId)) {
        await admin.from("payments").update({ status: "expired" }).eq("id", paymentId).eq("status", "created");
      }
      return json({ received: true, expired: true });
    }
  } catch (e) {
    return json({ error: e instanceof Error ? e.message : String(e) }, 500);
  }
  return json({ received: true });
});
