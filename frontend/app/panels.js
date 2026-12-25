"use client";
import { useEffect, useState } from "react";
import { api, button, input, list } from "./api";

const card = "rounded-2xl border border-orange-100 bg-white p-3 text-sm shadow-sm";

export function Browse({ token, changed }) {
  const [f, setF] = useState({ q: "", cuisine: "", diet: "", maxPrice: "", minRating: "", maxEtaMinutes: "", maxSpice: "" });
  const [dishes, setDishes] = useState([]);
  const [note, setNote] = useState("");
  const load = async path => {
    setNote("Loading…");
    try { const d = await api(path, token); setDishes(d); setNote(d.length ? "" : "No matching dishes."); }
    catch (e) { setNote(e.message); }
  };
  const search = () => load(`dishes?${new URLSearchParams(Object.entries(f).filter(([, v]) => v))}`);
  useEffect(() => { search(); }, []);

  async function add(d, replace = false) {
    try { await api("cart/items", token, "POST", { dishId: d.id, quantity: 1, replace }); setNote(`Added ${d.name}`); changed(); }
    catch (e) {
      if (e.code === "different_restaurant" && confirm("Replace the cart from the other restaurant?")) return add(d, true);
      setNote(e.message);
    }
  }

  return (
    <div className="min-h-0 flex-1 space-y-2 overflow-y-auto">
      <form className="grid grid-cols-2 gap-2 sm:grid-cols-4" onSubmit={e => { e.preventDefault(); search(); }}>
        {[["q", "Dish name"], ["cuisine", "Cuisine"], ["maxPrice", "Max ₹"], ["minRating", "Min rating"], ["maxEtaMinutes", "Max minutes"], ["maxSpice", "Max spice 1-5"]].map(([k, label]) =>
          <input key={k} className={input} placeholder={label} aria-label={label} value={f[k]} onChange={e => setF({ ...f, [k]: e.target.value })} />)}
        <select className={input} aria-label="Diet" value={f.diet} onChange={e => setF({ ...f, diet: e.target.value })}>
          <option value="">My diet</option><option>veg</option><option>jain</option><option>eggetarian</option>
        </select>
        <button className={button}>Search</button>
      </form>
      <p role="status" className="text-sm text-orange-700">{note}</p>
      {dishes.map(d => (
        <div key={d.id} className={`${card} flex items-center justify-between gap-3`}>
          <div>
            <p className="font-semibold">{d.name} · ₹{d.price}</p>
            <button className="text-orange-700 underline" onClick={() => load(`restaurants/${d.restaurantId}/menu`)}>{d.restaurantName}</button>
            <p className="text-stone-500">{d.vegType} · spice {d.spiceLevel} · ★ {d.rating} · {d.etaMinutes} min{d.allergens.length > 0 && ` · contains ${d.allergens.join(", ")}`}</p>
          </div>
          <button className={button} disabled={!d.open} onClick={() => add(d)}>{d.open ? "Add" : "Closed"}</button>
        </div>
      ))}
    </div>
  );
}

export function Cart({ token, cart, orders, changed }) {
  const [preview, setPreview] = useState(null);
  const [agreed, setAgreed] = useState(false);
  const [error, setError] = useState("");
  useEffect(() => { setPreview(null); setAgreed(false); }, [JSON.stringify(cart?.items)]);
  const act = async fn => { setError(""); try { await fn(); } catch (e) { setError(e.message); setPreview(null); } };
  const quantity = (id, n) => act(async () => { await api(`cart/items/${id}`, token, "PUT", { quantity: n }); changed(); });
  const review = () => act(async () => { setAgreed(false); setPreview(await api("orders/preview", token, "POST")); });
  const place = () => {
    if (preview.requiresExtraConfirmation && !agreed) return setAgreed(true);
    act(async () => {
      await api("orders", token, "POST", { confirmationId: preview.confirmationId, confirmedTotal: agreed ? preview.cart.total : null });
      setPreview(null); changed();
    });
  };

  return (
    <aside className="max-h-72 space-y-3 overflow-y-auto md:max-h-full">
      <div className={card}>
        <h2 className="font-bold">🛒 Your cart</h2>
        {cart?.items.length ? <>
          <p className="text-stone-500">{cart.restaurantName} · {cart.etaMinutes} min</p>
          {cart.items.map(l => (
            <div key={l.dishId} className="mt-2 flex items-center justify-between gap-2">
              <span>{l.name}<br />₹{l.lineTotal}</span>
              <span className="flex items-center gap-2">
                <button aria-label="Remove one" onClick={() => quantity(l.dishId, l.quantity - 1)}>➖</button>{l.quantity}
                <button aria-label="Add one" onClick={() => quantity(l.dishId, l.quantity + 1)}>➕</button>
              </span>
            </div>
          ))}
          <p className="my-2 border-t pt-2 font-semibold">Total ₹{cart.total}</p>
          {cart.overBudget && <p className="text-amber-700">Above your ₹{cart.budget} budget</p>}
          {preview ? <button className={`${button} w-full`} onClick={place}>{agreed ? `Above ₹2000. Confirm ₹${preview.cart.total}` : `Yes, place ₹${preview.cart.total}`}</button>
            : <button className={`${button} w-full`} onClick={review}>Review order</button>}
        </> : <p className="text-stone-500">Nothing here yet 🍽️</p>}
        {error && <p role="alert" className="text-red-700">{error}</p>}
      </div>
      {orders.slice(0, 5).map(o => (
        <div key={o.orderId} className={card}>
          <p className="font-semibold text-orange-700">{o.status.replaceAll("_", " ")}</p>
          <p>{o.items.map(l => `${l.quantity} × ${l.name}`).join(", ")}</p>
          <p className="text-stone-500">₹{o.total} · ETA {o.etaMinutes} min</p>
          {["PLACED", "ACCEPTED"].includes(o.status) && <button className="text-red-700 underline"
            onClick={() => confirm("Cancel this order?") && act(async () => { await api(`orders/${o.orderId}/cancel`, token, "POST"); changed(); })}>Cancel order</button>}
        </div>
      ))}
    </aside>
  );
}

export function Profile({ token }) {
  const [f, setF] = useState(null);
  const [note, setNote] = useState("");
  const show = p => setF({ ...p, allergens: p.allergens.join(", ") });
  useEffect(() => { api("profile", token).then(show).catch(e => setNote(e.message)); }, []);
  if (!f) return <p className="flex-1">{note || "Loading…"}</p>;
  const field = (k, label) => <label className="block text-sm">{label}<input className={input} value={f[k] ?? ""} onChange={e => setF({ ...f, [k]: e.target.value })} /></label>;
  async function save(e) {
    e.preventDefault();
    try {
      show(await api("profile", token, "PUT", { ...f, allergens: list(f.allergens), budget: Number(f.budget), lat: f.lat ? Number(f.lat) : null, lng: f.lng ? Number(f.lng) : null }));
      setNote("Saved");
    } catch (x) { setNote(x.message); }
  }
  return (
    <form onSubmit={save} className="min-h-0 flex-1 space-y-2 overflow-y-auto">
      {field("address", "Address")}{field("city", "City")}
      <label className="block text-sm">Diet<select className={input} value={f.diet} onChange={e => setF({ ...f, diet: e.target.value })}>{["veg", "jain", "eggetarian", "nonveg"].map(d => <option key={d}>{d}</option>)}</select></label>
      {field("allergens", "Allergens, comma separated")}{field("budget", "Default budget (₹)")}
      {field("lat", "Latitude (optional, for delivery time)")}{field("lng", "Longitude (optional)")}
      <button className={button}>Save profile</button>
      <p role="status">{note}</p>
    </form>
  );
}
