// MultiFlix DEV card checkout: creates a Stripe Checkout Session (hosted page) for a pending payment.
// Requires secrets: STRIPE_SECRET_KEY (sk_test_... or rk_test_...), optional STRIPE_WEBHOOK_SECRET.
// Request: POST { payment_id } with the user's Supabase JWT (Authorization: Bearer <access_token>).
// Response: { payment_id, checkout_url }.
import { createClient } from "jsr:@supabase/supabase-js@2";

const STRIPE_SECRET = Deno.env.get("STRIPE_SECRET_KEY") ?? "";
const SUPABASE_URL = Deno.env.get("SUPABASE_URL")!;
const ANON = Deno.env.get("SUPABASE_ANON_KEY")!;
const SERVICE = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const RETURN_URL = Deno.env.get("STRIPE_RETURN_URL") ?? "https://multiflix.tv/payment-return";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method" }, 405);
  if (!STRIPE_SECRET) return json({ error: "card_not_configured" }, 503);
  const auth = req.headers.get("authorization") ?? "";
  const token = auth.toLowerCase().startsWith("bearer ") ? auth.slice(7) : "";
  if (!token) return json({ error: "unauthorized" }, 401);
  const userClient = createClient(SUPABASE_URL, ANON, { global: { headers: { Authorization: `Bearer ${token}` } } });
  const { data: u, error: uerr } = await userClient.auth.getUser();
  if (uerr || !u?.user) return json({ error: "unauthorized" }, 401);

  let body: any;
  try { body = await req.json(); } catch { return json({ error: "bad_json" }, 400); }
  const paymentId = String(body?.payment_id ?? "");
  if (!/^[0-9a-f-]{36}$/i.test(paymentId)) return json({ error: "payment_id" }, 400);

  const admin = createClient(SUPABASE_URL, SERVICE, { auth: { persistSession: false } });
  const { data: pay, error } = await admin.from("payments").select("*").eq("id", paymentId).maybeSingle();
  if (error || !pay) return json({ error: "payment_not_found" }, 404);
  if (pay.user_id !== u.user.id) return json({ error: "forbidden" }, 403);
  if (pay.checkout_url && ["created", "pending"].includes(pay.status)) {
    return json({ payment_id: pay.id, checkout_url: pay.checkout_url });
  }
  if (pay.status !== "created") return json({ error: "payment_not_created", status: pay.status }, 409);

  const { data: plan } = await admin.from("plans").select("name,code").eq("code", pay.plan_code).maybeSingle();
  const params = new URLSearchParams();
  params.set("mode", "payment");
  params.set("success_url", `${RETURN_URL}?paid=1&payment_id=${pay.id}`);
  params.set("cancel_url", `${RETURN_URL}?paid=0&payment_id=${pay.id}`);
  params.set("client_reference_id", pay.id);
  params.set("metadata[payment_id]", pay.id);
  params.set("metadata[user_id]", pay.user_id ?? "");
  params.set("metadata[plan_code]", pay.plan_code ?? "");
  params.set("line_items[0][quantity]", "1");
  params.set("line_items[0][price_data][currency]", String(pay.currency).toLowerCase());
  params.set("line_items[0][price_data][unit_amount]", String(pay.amount_cents));
  params.set("line_items[0][price_data][product_data][name]", `MultiFlix — ${plan?.name ?? pay.plan_code}`);
  if (u.user.email) params.set("customer_email", u.user.email);

  const res = await fetch("https://api.stripe.com/v1/checkout/sessions", {
    method: "POST",
    headers: { "Authorization": `Bearer ${STRIPE_SECRET}`, "content-type": "application/x-www-form-urlencoded" },
    body: params.toString(),
  });
  const data = await res.json();
  if (!res.ok) {
    console.error("stripe_error", res.status, JSON.stringify(data).slice(0, 500));
    return json({ error: "stripe_error", detail: data?.error?.message ?? res.status }, 502);
  }
  await admin.from("payments").update({ psp_id: data.id, checkout_url: data.url }).eq("id", pay.id);
  return json({ payment_id: pay.id, checkout_url: data.url, session_id: data.id });
});
