export async function connect(url, token) {
  let session, id = 0;
  async function rpc(method, params, notify) {
    const res = await fetch(url, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`, "Content-Type": "application/json",
        Accept: "application/json, text/event-stream",
        ...(session && { "Mcp-Session-Id": session }),
      },
      body: JSON.stringify({ jsonrpc: "2.0", method, params, ...(!notify && { id: ++id }) }),
    });
    if (res.status === 401) throw new Error("Session expired. Please log in again.");
    if (!res.ok) throw new Error(`Backend error ${res.status}`);
    session = res.headers.get("mcp-session-id") || session;
    if (notify) return;
    const body = await res.text();
    const data = body.trimStart().startsWith("{")
      ? [body] : body.split("\n").filter(l => l.startsWith("data:")).map(l => l.slice(5));
    const msg = data.map(d => JSON.parse(d)).find(m => m.id === id);
    if (!msg || msg.error) throw new Error(msg?.error?.message || "Empty MCP response");
    return msg.result;
  }
  await rpc("initialize", { protocolVersion: "2025-06-18", capabilities: {}, clientInfo: { name: "genie", version: "1" } });
  await rpc("notifications/initialized", undefined, true);
  return {
    tools: async () => (await rpc("tools/list", {})).tools,
    call: async (name, args = {}) => {
      const r = await rpc("tools/call", { name, arguments: args });
      const text = r.content?.[0]?.text;
      if (!r.isError) return { ok: true, data: r.structuredContent ?? text };
      try { return { ok: false, data: JSON.parse(text) }; } catch { return { ok: false, data: { message: text } }; }
    },
  };
}
