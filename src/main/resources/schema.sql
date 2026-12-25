CREATE TABLE IF NOT EXISTS users (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  email TEXT NOT NULL UNIQUE,
  password_hash TEXT,
  address TEXT,
  city TEXT NOT NULL,
  lat DOUBLE PRECISION,
  lng DOUBLE PRECISION,
  diet TEXT NOT NULL CHECK (diet IN ('veg','jain','eggetarian','nonveg')),
  allergens TEXT NOT NULL DEFAULT '',
  budget INT NOT NULL CHECK (budget > 0)
);
CREATE TABLE IF NOT EXISTS restaurants (
  id TEXT PRIMARY KEY, name TEXT NOT NULL, city TEXT NOT NULL, cuisine TEXT NOT NULL,
  description TEXT, lat DOUBLE PRECISION NOT NULL, lng DOUBLE PRECISION NOT NULL,
  rating DOUBLE PRECISION NOT NULL, open_hours TEXT, is_open BOOLEAN NOT NULL, price_band INT NOT NULL
);
CREATE TABLE IF NOT EXISTS menu_items (
  id TEXT PRIMARY KEY, restaurant_id TEXT NOT NULL REFERENCES restaurants(id), name TEXT NOT NULL,
  veg_type TEXT NOT NULL CHECK (veg_type IN ('veg','egg','nonveg')),
  jain_friendly BOOLEAN NOT NULL, spice_level INT NOT NULL, allergens TEXT NOT NULL DEFAULT '',
  price INT NOT NULL, prep_minutes INT NOT NULL, rating DOUBLE PRECISION NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_menu_restaurant ON menu_items(restaurant_id);
CREATE TABLE IF NOT EXISTS carts (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id BIGINT NOT NULL UNIQUE REFERENCES users(id),
  restaurant_id TEXT REFERENCES restaurants(id)
);
CREATE TABLE IF NOT EXISTS cart_items (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  cart_id BIGINT NOT NULL REFERENCES carts(id),
  dish_id TEXT NOT NULL REFERENCES menu_items(id),
  quantity INT NOT NULL CHECK (quantity BETWEEN 1 AND 50),
  UNIQUE (cart_id, dish_id)
);
CREATE TABLE IF NOT EXISTS orders (
  id UUID PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users(id),
  restaurant_id TEXT NOT NULL REFERENCES restaurants(id), items_json TEXT NOT NULL,
  total INT NOT NULL, eta_minutes INT NOT NULL, prep_minutes INT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL, cancelled_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_orders_user ON orders(user_id);
CREATE TABLE IF NOT EXISTS order_confirmations (
  confirmation_id UUID PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users(id),
  cart_snapshot_hash TEXT NOT NULL, total INT NOT NULL,
  expires_at TIMESTAMPTZ NOT NULL, used_at TIMESTAMPTZ
);
CREATE TABLE IF NOT EXISTS eval_tokens (
  token_hash TEXT PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- Supabase exposes public tables through its Data API. RLS with no policies blocks that route;
-- the backend connects as the table owner and is unaffected.
ALTER TABLE users ENABLE ROW LEVEL SECURITY;
ALTER TABLE restaurants ENABLE ROW LEVEL SECURITY;
ALTER TABLE menu_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE carts ENABLE ROW LEVEL SECURITY;
ALTER TABLE cart_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE orders ENABLE ROW LEVEL SECURITY;
ALTER TABLE order_confirmations ENABLE ROW LEVEL SECURITY;
ALTER TABLE eval_tokens ENABLE ROW LEVEL SECURITY;
