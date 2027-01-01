// MultiFlix DEV crypto payment watcher.
// Invoked by pg_cron (via pg_net) with header x-watch-secret.
// Scans USDC/USDT transfers to the configured deposit addresses and fulfils matching
// pending orders through the service-role RPC payment_match_crypto.
import { createClient } from "jsr:@supabase/supabase-js@2";
import { PublicKey } from "npm:@solana/web3.js@1.98.0";
import { getAssociatedTokenAddressSync } from "npm:@solana/spl-token@0.4.9";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL")!;
const SERVICE_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const WATCH_SECRET = Deno.env.get("PAYMENTS_WATCH_SECRET") ?? "";
const BASE_RPCS = ["https://base-rpc.publicnode.com", "https://base.drpc.org", "https://1rpc.io/base"];
const SOLANA_RPCS = ["https://api.mainnet-beta.solana.com", "https://solana-rpc.publicnode.com"];
const TRANSFER_TOPIC = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";
const BASE_WINDOW_BLOCKS = 500;

const db = createClient(SUPABASE_URL, SERVICE_KEY, { auth: { persistSession: false } });

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
}

async function rpcAny(urls: string[], method: string, params: unknown[]) {
  let lastErr: unknown = null;
  for (const url of urls) {
    try {
      const res = await fetch(url, {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ jsonrpc: "2.0", id: 1, method, params }),
      });
      if (!res.ok) throw new Error(`http ${res.status}`);
      const data = await res.json();
      if (data.error) throw new Error(data.error.message ?? JSON.stringify(data.error));
      return data.result;
    } catch (e) {
      lastErr = e;
    }
  }
  throw lastErr instanceof Error ? lastErr : new Error(String(lastErr));
}

async function match(rail: string, amount: number, tx: string, from: string) {
  const { data, error } = await db.rpc("payment_match_crypto", {
    p_rail: rail, p_amount: amount, p_tx_hash: tx, p_from: from,
  });
  if (error) {
    console.error("match_error", rail, tx, error.message);
    return null;
  }
  if (data) console.log("matched", rail, tx, amount, JSON.stringify(data));
  return data;
}

async function watchBase(rail: string, address: string, contract: string, decimals: number) {
  const head = parseInt(await rpcAny(BASE_RPCS, "eth_blockNumber", []), 16);
  const { data: cur } = await db.from("crypto_watch").select("last_block").eq("rail", rail).maybeSingle();
  let from = cur?.last_block ? Number(cur.last_block) + 1 : head - BASE_WINDOW_BLOCKS + 1;
  if (from > head) from = head - BASE_WINDOW_BLOCKS + 1;
  if (head - from > 1500) from = head - 1500;
  const topic = "0x" + address.toLowerCase().replace(/^0x/, "").padStart(64, "0");
  const logs: any[] = await rpcAny(BASE_RPCS, "eth_getLogs", [{
    address: contract.toLowerCase(),
    fromBlock: "0x" + from.toString(16),
    toBlock: "0x" + head.toString(16),
    topics: [TRANSFER_TOPIC, null, topic],
  }]);
  let matched = 0;
  for (const log of logs) {
    const tx = String(log.transactionHash).toLowerCase();
    const amount = Number(BigInt(log.data)) / Math.pow(10, decimals);
    const sender = "0x" + String(log.topics[1]).slice(-40);
    if (await match(rail, amount, tx, sender)) matched++;
  }
  await db.rpc("payment_watch_result", { p_rail: rail, p_block: head });
  return { rail, head, scanned: logs.length, matched };
}

function solAta(owner: string, mint: string): string {
  return getAssociatedTokenAddressSync(new PublicKey(mint), new PublicKey(owner)).toBase58();
}

async function watchSolana(rail: string, owner: string, mint: string) {
  const tokenAccount = solAta(owner, mint);
  const { data: cur } = await db.from("crypto_watch").select("last_signature").eq("rail", rail).maybeSingle();
  const sigs: any[] = await rpcAny(SOLANA_RPCS, "getSignaturesForAddress", [tokenAccount, { limit: 25 }]);
  const ordered = [...(sigs ?? [])].reverse(); // oldest first
  let newest = cur?.last_signature ?? null;
  // On the first run, only remember the latest signature (do not scan history).
  if (!newest) {
    await db.rpc("payment_watch_result", { p_rail: rail, p_signature: ordered[ordered.length - 1]?.signature ?? null });
    return { rail, tokenAccount, scanned: 0, matched: 0, baseline: true };
  }
  const startIdx = ordered.findIndex((s) => s.signature === cur?.last_signature);
  const toScan = startIdx >= 0 ? ordered.slice(startIdx + 1) : ordered.slice(-5);
  let matched = 0;
  for (const s of toScan) {
    if (s.err) continue;
    const tx = s.signature as string;
    const tr = await rpcAny(SOLANA_RPCS, "getTransaction", [tx, { encoding: "jsonParsed", maxSupportedTransactionVersion: 0 }]);
    if (!tr) continue;
    const pre = tr.meta?.preTokenBalances ?? [];
    const post = tr.meta?.postTokenBalances ?? [];
    for (const p of post) {
      if (p.mint !== mint) continue;
      const prev = pre.find((b: any) => b.accountIndex === p.accountIndex)?.uiTokenAmount?.uiAmount ?? 0;
      const now = p?.uiTokenAmount?.uiAmount ?? 0;
      const delta = Number(now) - Number(prev);
      if (!(delta > 0)) continue;
      const from = String(tr?.transaction?.message?.accountKeys?.[0] ?? "");
      if (await match(rail, delta, tx, from)) matched++;
    }
    newest = tx;
  }
  if (newest) await db.rpc("payment_watch_result", { p_rail: rail, p_signature: newest });
  return { rail, tokenAccount, scanned: toScan.length, matched };
}

async function refreshFx() {
  try {
    const res = await fetch("https://api.frankfurter.app/latest?from=EUR&to=USD", { redirect: "follow" });
    if (!res.ok) return null;
    const data = await res.json();
    const rate = Number(data?.rates?.USD);
    if (!(rate > 0.5 && rate < 2.0)) return null;
    const { data: last } = await db.from("fx_rates").select("rate,fetched_at").eq("base", "EUR").eq("quote", "USD")
      .order("fetched_at", { ascending: false }).limit(1).maybeSingle();
    const old = last ? Math.abs(Number(last.rate) - rate) / rate > 0.002 : true;
    const stale = last ? (Date.now() - new Date(last.fetched_at).getTime()) > 12 * 3600 * 1000 : true;
    if (old || stale) await db.from("fx_rates").insert({ base: "EUR", quote: "USD", rate });
    return rate;
  } catch (e) {
    console.error("fx_refresh_failed", String(e));
    return null;
  }
}

Deno.serve(async (req) => {
  const secret = req.headers.get("x-watch-secret") ?? "";
  if (!WATCH_SECRET || secret !== WATCH_SECRET) return json({ error: "forbidden" }, 403);
  const out: Record<string, unknown> = {};
  try {
    out.fx = await refreshFx();
    const { data: expired } = await db.rpc("payment_expire_stale");
    out.expired = expired;
    const { data: rails, error } = await db
      .from("payment_methods")
      .select("code,network,address,token_contract,token_decimals")
      .eq("kind", "crypto").eq("active", true);
    if (error) throw new Error(error.message);
    for (const r of rails ?? []) {
      try {
        if (r.network === "base") out[r.code] = await watchBase(r.code, r.address, r.token_contract, r.token_decimals ?? 6);
        else if (r.network === "solana") out[r.code] = await watchSolana(r.code, r.address, r.token_contract);
      } catch (e) {
        const msg = (e instanceof Error ? e.message : String(e)).slice(0, 400);
        console.error("watch_failed", r.code, msg);
        await db.rpc("payment_watch_result", { p_rail: r.code, p_error: msg });
        out[r.code] = { error: msg };
      }
    }
  } catch (e) {
    return json({ error: e instanceof Error ? e.message : String(e), out }, 500);
  }
  return json({ ok: true, out });
});
