// Streams one model turn. Returns the raw parts (thought signatures must be sent back unchanged).
export async function generate(body, onText) {
  const model = process.env.GEMINI_MODEL || "gemini-flash-latest";
  let res;
  for (let attempt = 0; attempt < 3; attempt++) {
    res = await fetch(
        `https://generativelanguage.googleapis.com/v1beta/models/${model}:streamGenerateContent?alt=sse`,
        { method: "POST", headers: { "x-goog-api-key": process.env.GEMINI_API_KEY, "Content-Type": "application/json" },
          body: JSON.stringify(body) });
    if (res.status !== 503) break;
    await new Promise(r => setTimeout(r, 2000 * (attempt + 1)));
  }
  if (!res.ok) throw new Error(res.status === 429
      ? "Gemini rate limit reached. Wait a minute and retry." : `Gemini error ${res.status}`);

  const parts = [], decoder = new TextDecoder();
  let buffer = "";
  for await (const chunk of res.body) {
    buffer += decoder.decode(chunk, { stream: true });
    const lines = buffer.split("\n");
    buffer = lines.pop();
    for (const line of lines.filter(l => l.startsWith("data:"))) {
      for (const p of JSON.parse(line.slice(5)).candidates?.[0]?.content?.parts || []) {
        parts.push(p);
        if (p.text && !p.thought) onText(p.text);
      }
    }
  }
  return parts;
}