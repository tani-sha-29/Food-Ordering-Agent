"use client";
import { useCallback, useEffect, useRef, useState } from "react";
import { api, button, input, list } from "./api";
import { Browse, Cart, Profile } from "./panels";

const IDEAS = ["🌶️ Spicy under ₹300", "🥗 A light lunch", "🍮 Something sweet", "⚡ Food in 40 minutes"];

export default function Page() {
  const [token, setToken] = useState(null);
  useEffect(() => setToken(localStorage.getItem("token")), []);
  const save = t => { t ? localStorage.setItem("token", t) : localStorage.removeItem("token"); setToken(t); };
  return token ? <Genie token={token} logout={() => save(null)} /> : <Login onToken={save} />;
}

function Login({ onToken }) {
  const [f, setF] = useState({ email: "", password: "", diet: "veg", allergens: "", city: "Bengaluru", budget: 500, address: "" });
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const field = (k, props) => <input className={input} value={f[k]} onChange={e => setF({ ...f, [k]: e.target.value })} {...props} />;
  const select = (k, options) => <select className={input} value={f[k]} onChange={e => setF({ ...f, [k]: e.target.value })}>{options.map(o => <option key={o}>{o}</option>)}</select>;

  async function go(mode) {
    setBusy(true); setError("");
    const profile = { diet: f.diet, city: f.city, budget: Number(f.budget), allergens: list(f.allergens), address: f.address };
    const [path, body] = {
      login: ["auth/login", { email: f.email, password: f.password }],
      signup: ["auth/signup", { email: f.email, password: f.password, profile }],
      guest: ["eval/token", profile],
    }[mode];
    try { onToken((await api(path, null, "POST", body)).token); }
    catch (e) { setError(mode === "signup" && f.password.length < 8 ? "Password needs at least 8 characters." : e.message); }
    setBusy(false);
  }

  return (
    <main className="mx-auto my-8 max-w-sm space-y-3 rounded-3xl border border-orange-100 bg-white p-6 shadow-xl shadow-orange-100">
      <h1 className="text-center text-3xl font-bold text-orange-600">🧞 Twiggy Genie</h1>
      <p className="text-center text-sm text-stone-500">Your wish, delivered.</p>
      {field("email", { placeholder: "Email", type: "email" })}
      {field("password", { placeholder: "Password (8+ characters)", type: "password" })}
      <button className={`${button} w-full`} disabled={busy} onClick={() => go("login")}>Log in</button>
      <p className="pt-3 text-sm text-stone-500">New here? Set your profile, then sign up or try as a guest.</p>
      {select("diet", ["veg", "jain", "eggetarian", "nonveg"])}
      {field("allergens", { placeholder: "Allergens, comma separated" })}
      {field("address", { placeholder: "Delivery address" })}
      {select("city", ["Bengaluru", "Mumbai", "Delhi", "Hyderabad", "Chennai", "Pune"])}
      {field("budget", { type: "number", min: 1, "aria-label": "Budget in rupees" })}
      <div className="flex gap-2">
        <button className={button} disabled={busy} onClick={() => go("signup")}>Sign up</button>
        <button className="rounded border border-stone-300 px-4 py-2" disabled={busy} onClick={() => go("guest")}>Guest</button>
      </div>
      {error && <p role="alert" className="text-red-700">{error}</p>}
    </main>
  );
}

function Genie({ token, logout }) {
  const [messages, setMessages] = useState([]);
  const [text, setText] = useState("");
  const [busy, setBusy] = useState(false);
  const [pending, setPending] = useState(null);
  const [cart, setCart] = useState(null);
  const [orders, setOrders] = useState([]);
  const [tab, setTab] = useState("Chat");
  const [updates, setUpdates] = useState([]);
  const seen = useRef({});

  const refresh = useCallback(async () => {
    try {
      const [c, o] = await Promise.all([api("cart", token), api("orders", token)]);
      for (const x of o) {
        if (seen.current[x.orderId] && seen.current[x.orderId] !== x.status) setUpdates(u => [...u, `🛵 Your ₹${x.total} order is now ${x.status.replaceAll("_", " ")}`]);
        seen.current[x.orderId] = x.status;
      }
      setCart(c); setOrders(o);
    } catch (e) { if (e.status === 401) logout(); }
  }, [token]);
  useEffect(() => { refresh(); const t = setInterval(refresh, 10000); return () => clearInterval(t); }, [refresh]);

  async function submit(value) {
    if (!value.trim() || busy) return;
    const history = [...messages, { role: "user", text: value }];
    const reply = { role: "model", text: "", tools: [] };
    const show = () => setMessages([...history, { ...reply }]);
    setText(""); setBusy(true); show(); setPending(null);
    try {
      const res = await fetch("/api/chat", {
        method: "POST", headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
        body: JSON.stringify({ messages: history.map(({ role, text }) => ({ role, text: text || "(no reply)" })), pending, lastOrderId: orders[0]?.orderId }),
      });
      if (!res.ok) throw new Error(`Request failed (${res.status})`);
      const reader = res.body.pipeThrough(new TextDecoderStream()).getReader();
      let buffer = "";
      for (let r = await reader.read(); !r.done; r = await reader.read()) {
        const lines = (buffer + r.value).split("\n");
        buffer = lines.pop();
        for (const e of lines.filter(Boolean).map(l => JSON.parse(l))) {
          if (e.type === "text") reply.text += e.text;
          if (e.type === "tool") { reply.tools = [...reply.tools, e]; refresh(); }
          if (e.type === "done") setPending(e.pending);
          show();
        }
      }
    } catch (e) { reply.text += `\n${e.message}`; show(); }
    setBusy(false); refresh();
  }

  return (
    <main className="mx-auto grid h-dvh max-w-5xl gap-4 p-4 md:grid-cols-[1fr_19rem]">
      <section className="flex min-h-0 flex-col gap-3">
        <header className="flex items-center justify-between rounded-2xl bg-gradient-to-r from-orange-600 to-amber-500 px-4 py-3 text-white"><h1 className="text-lg font-bold">🧞 Twiggy Genie</h1><button onClick={logout} className="text-sm underline">Log out</button></header>
        <nav className="flex gap-2">{["Chat", "Browse", "Profile"].map(t => <button key={t} onClick={() => setTab(t)} className={`rounded-full px-4 py-1 text-sm ${tab === t ? "bg-orange-600 text-white" : "bg-orange-100"}`}>{t}</button>)}</nav>
        {tab === "Browse" && <Browse token={token} changed={() => { setPending(null); refresh(); }} />}
        {tab === "Profile" && <Profile token={token} />}
        {tab === "Chat" && <>
        <div className="flex-1 space-y-3 overflow-y-auto" aria-live="polite">
          {!messages.length && (
            <div className="py-10 text-center">
              <p className="text-5xl">🍛</p>
              <p className="my-3 text-lg font-semibold">What are you craving?</p>
              <div className="flex flex-wrap justify-center gap-2">
                {IDEAS.map(idea => <button key={idea} onClick={() => submit(idea.slice(idea.indexOf(" ") + 1))} className="rounded-full border border-orange-200 bg-white px-3 py-1 text-sm hover:bg-orange-100">{idea}</button>)}
              </div>
            </div>
          )}
          {messages.map((m, i) => (
            <div key={i} className={m.role === "user" ? "ml-10 rounded-2xl rounded-br-sm bg-orange-600 p-3 text-white" : "mr-10 rounded-2xl rounded-bl-sm border border-orange-100 bg-white p-3 shadow-sm"}>
              {m.tools?.length > 0 && (
                <details className="mb-2 text-xs text-stone-600">
                  <summary className="cursor-pointer">{m.tools.length} tool call(s)</summary>
                  {m.tools.map((t, j) => <pre key={j} className="mt-1 whitespace-pre-wrap break-all rounded bg-stone-100 p-2">{`${t.ok ? "✓" : "✗"} ${t.name} ${JSON.stringify(t.args)}\n→ ${t.result}`}</pre>)}
                </details>
              )}
              <p className="whitespace-pre-wrap">{m.text || <span className="animate-pulse">🧞 Cooking up an answer…</span>}</p>
            </div>
          ))}
          {updates.map((u, i) => <p key={i} className="rounded-xl bg-amber-100 p-2 text-sm">{u}</p>)}
        </div>
        {pending && <button className={button} onClick={() => submit("yes")}>Yes, place order (₹{pending.total})</button>}
        <form className="flex gap-2" onSubmit={e => { e.preventDefault(); submit(text); }}>
          <input className={input} value={text} onChange={e => setText(e.target.value)} placeholder="What would you like to eat?" />
          <button className={button} disabled={busy}>Send</button>
        </form>
        </>}
      </section>
      <Cart token={token} cart={cart} orders={orders} changed={() => { setPending(null); refresh(); }} />
    </main>
  );
}
