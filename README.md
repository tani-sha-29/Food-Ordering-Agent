# Twiggy Genie: Phase 1 (Commerce API)

Java 21, Maven 3.9+, a Supabase (PostgreSQL) project.

## Run
1. Copy `.env.example` to `.env` and fill it in (read automatically from the working directory).
2. Put `restaurants.json` and `dishes.json` in `src/main/resources/data/` (or set `DATA_DIR`).
3. First run with `SEED_DATA=true`, later `false`. Tables are created on startup.

    mvn clean package
    java -Xmx384m -XX:+UseSerialGC -jar target/twiggy-genie-0.1.0.jar

## Get a test token

    curl -X POST localhost:8080/api/eval/token -H "Content-Type: application/json" \
      -d '{"diet":"veg","allergens":["peanut"],"city":"Bengaluru","budget":500}'

Send it as `Authorization: Bearer <token>`. Tokens last 7 days.

## Endpoints
| Method | Path | Notes |
|---|---|---|
| POST | /api/auth/signup | `{email, password, profile:{city, diet, allergens, budget, address, lat, lng}}` |
| POST | /api/auth/login | `{email, password}` |
| GET, PUT | /api/profile | |
| GET | /api/restaurants, /api/dishes | `q, cuisine, diet, minRating, maxPrice, maxPriceBand, maxEtaMinutes, minSpice, maxSpice, limit` |
| GET | /api/restaurants/{id}/menu | |
| GET | /api/cart | |
| POST | /api/cart/items | `{dishId, quantity, replace}` |
| PUT | /api/cart/items/{dishId} | `{quantity}`, 0 removes |
| POST | /api/orders/preview | returns `confirmationId` (5 minutes) |
| POST | /api/orders | `{confirmationId, confirmedTotal}` |
| GET | /api/orders, /api/orders/{id} | history, tracking |
| POST | /api/orders/{id}/cancel | while PLACED or ACCEPTED |

## Design choices and limits
- ETA = prep minutes + 3 minutes per km (20 km/h, straight line). Without coordinates, the city's restaurant centroid is used.
- `is_open` decides open or closed. Set `ENFORCE_OPEN_HOURS=true` to also apply `open_hours` in IST.
- The budget is advisory (`overBudget`); the agent should respect it. Above ₹2000, `confirmedTotal` is required.
- Order status is computed from timestamps. `SIM_SECONDS_PER_MINUTE` speeds up the simulation.
- A confirmation id proves a preview happened, not that the user said yes. Genie must enforce that in Phase 3.
- Description sanitizing is pattern-based and best effort. Server-side checks are the real protection.
- `/api/eval/token` is public, as the test contract requires, and has no rate limit.
