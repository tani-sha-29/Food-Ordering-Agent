# Genie web
1. Copy `.env.example` to `.env.local` and fill it in (no trailing slash on the URL).
2. `npm install` then `npm run dev`, and open http://localhost:3000.

Vercel: import the repo, set Root Directory to this folder, add the same variables.

The model cannot call `place_order`: the server calls it only when the reply right after a preview is "yes" (twice above ₹2000).
The pending preview is held by the browser; the backend still verifies the confirmation id and cart.
