export const input = "w-full rounded-xl border border-orange-200 bg-white px-3 py-2 outline-orange-500";
export const button = "rounded-xl bg-orange-600 px-4 py-2 font-medium text-white hover:bg-orange-700 disabled:opacity-40";
export const list = s => s.split(",").map(x => x.trim()).filter(Boolean);

export async function api(path, token, method = "GET", body) {
  const res = await fetch(`/backend/${path}`, {
    method, body: body && JSON.stringify(body),
    headers: { "Content-Type": "application/json", ...(token && { Authorization: `Bearer ${token}` }) },
  });
  const data = await res.json().catch(() => null);
  if (!res.ok) {
    const fallback = res.status === 401 ? "Please log in again." : "Server unreachable. It may be waking up; retry in a minute.";
    throw Object.assign(new Error(data?.message || fallback), { code: data?.error, status: res.status });
  }
  return data;
}
