// Parse an inbound command on `<base>/cmd/<action>` and produce an ack for
// `<base>/cmd/ack`. The segment(s) after `cmd/` are the action; an `ack`
// action is never treated as inbound. Every command should carry an `id`.

function parseCommand(topic, payloadUtf8) {
  const marker = "/cmd";
  const i = topic.indexOf(marker + "/");
  const action = i >= 0
    ? topic.slice(i + marker.length + 1)
    : (topic.endsWith(marker) ? "" : null);
  if (action == null) return null;
  if (action === "ack" || action.startsWith("ack/")) return null;
  let data = {};
  try { const d = JSON.parse(payloadUtf8 || "{}"); if (d && typeof d === "object") data = d; }
  catch { /* non-JSON body: keep action, empty data */ }
  return { action, topic, id: data.id != null ? String(data.id) : undefined, data };
}

// Dispatch table: typed ESL jobs map straight onto the admin REST API.
async function handleCommand(cmd, { eslAdminBaseUrl, fetchImpl = fetch }) {
  const t0 = Date.now();
  const ack = (ok, body) => ({ id: cmd.id, action: cmd.action, ok,
    ...(ok ? { result: body } : { error: String(body) }), ms: Date.now() - t0 });
  try {
    const job = cmd.action.replace(/^esl\//, "");
    const post = (path, b) => fetchImpl(`${eslAdminBaseUrl}${path}`,
      { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(b) })
      .then((r) => r.json());
    switch (job) {
      case "led": return ack(true, await post("/api/tag/led", {
        taskId: -1, priorTaskId: -1, product: [{
          prCode: cmd.data.prCode, ledState: cmd.data.ledState ?? 1,
          ledBrightness: cmd.data.brightness ?? 0, blinkingSpeed: cmd.data.blinkSpeed ?? 0,
          duration: cmd.data.durationMinutes ?? 5 }] }));
      case "page": return ack(true, await post("/api/tag/page/individual",
        { product: [{ prCode: cmd.data.prCode, pageNo: cmd.data.pageNo ?? 0 }] }));
      case "update": return ack(true, await post("/api/product", {
        taskId: -1, priorTaskId: -1, storeCode: cmd.data.storeCode ?? "",
        product: cmd.data.products ?? [] }));
      default: return ack(false, `unknownJob:${job}`);
    }
  } catch (e) { return ack(false, e.message || e); }
}

module.exports = { parseCommand, handleCommand };
