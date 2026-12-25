package com.twiggy.genie.commerce;

import com.twiggy.genie.auth.UserService;
import com.twiggy.genie.domain.*;
import com.twiggy.genie.error.ApiException;
import com.twiggy.genie.guard.Guardrails;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CartService {
    private final CartRepo carts;
    private final CartItemRepo items;
    private final DishRepo dishes;
    private final RestaurantRepo restaurants;
    private final ConfirmationRepo confirmations;
    private final UserService users;
    private final CatalogService catalog;

    CartService(CartRepo carts, CartItemRepo items, DishRepo dishes, RestaurantRepo restaurants,
                ConfirmationRepo confirmations, UserService users, CatalogService catalog) {
        this.carts = carts;
        this.items = items;
        this.dishes = dishes;
        this.restaurants = restaurants;
        this.confirmations = confirmations;
        this.users = users;
        this.catalog = catalog;
    }

    public record Line(String dishId, String name, int quantity, int unitPrice, int lineTotal) {}
    public record CartView(String restaurantId, String restaurantName, List<Line> items, int total,
                           int budget, boolean overBudget, int prepMinutes, int etaMinutes) {}

    public Cart lock(Long userId) {
        return carts.findByUserId(userId).orElseThrow(
                () -> new ApiException(HttpStatus.UNAUTHORIZED, "unknown_user", "User no longer exists"));
    }

    /** Adds to any quantity already in the cart. replace=true empties another restaurant's cart first. */
    public CartView addToCart(Long userId, String dishId, int quantity, boolean replace) {
        Cart cart = lock(userId);
        User user = users.get(userId);
        Dish dish = dish(dishId);
        check(user, dish);
        if (cart.restaurantId != null && !cart.restaurantId.equals(dish.restaurantId)) {
            if (!replace) {
                throw new ApiException(HttpStatus.CONFLICT, "different_restaurant",
                        "Cart holds another restaurant's items. Ask the user before replacing it.",
                        Map.of("cartRestaurantId", cart.restaurantId));
            }
            empty(cart);
        }
        CartItem item = items.findByCartIdOrderById(cart.id).stream()
                .filter(i -> i.dishId.equals(dishId)).findFirst().orElseGet(() -> {
                    CartItem n = new CartItem();
                    n.cartId = cart.id;
                    n.dishId = dishId;
                    return n;
                });
        item.quantity = validQuantity(item.quantity + validQuantity(quantity));
        items.save(item);
        cart.restaurantId = dish.restaurantId;
        confirmations.invalidateUnused(userId);
        return describe(user, cart);
    }

    /** Sets an exact quantity; 0 removes the line. */
    public CartView setQuantity(Long userId, String dishId, int quantity) {
        Cart cart = lock(userId);
        User user = users.get(userId);
        CartItem item = items.findByCartIdOrderById(cart.id).stream()
                .filter(i -> i.dishId.equals(dishId)).findFirst().orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "not_in_cart", "Dish is not in the cart"));
        if (quantity == 0) {
            items.delete(item);
            items.flush();
            if (items.findByCartIdOrderById(cart.id).isEmpty()) cart.restaurantId = null;
        } else {
            check(user, dish(dishId));
            item.quantity = validQuantity(quantity);
        }
        confirmations.invalidateUnused(userId);
        return describe(user, cart);
    }

    public CartView view(Long userId) {
        Cart cart = lock(userId);
        return describe(users.get(userId), cart);
    }

    public void empty(Cart cart) {
        items.deleteAll(items.findByCartIdOrderById(cart.id));
        items.flush();
        cart.restaurantId = null;
    }

    private Dish dish(String id) {
        return dishes.findById(id).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "dish_not_found", "No such dish"));
    }

    private static int validQuantity(int q) {
        if (q < 1 || q > 50) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "bad_quantity", "Quantity must be 1 to 50");
        }
        return q;
    }

    /** The single gate for allergen, diet, city and closed-restaurant rules. */
    public void check(User u, Dish d) {
        List<String> conflicts = Guardrails.conflicts(u.allergenList(), d.allergenList());
        if (!conflicts.isEmpty()) {
            throw refuse("allergen_conflict", d.name + " contains " + String.join(", ", conflicts),
                    Map.of("dishId", d.id, "allergens", conflicts));
        }
        if (!Guardrails.dietAllows(u.diet, d.vegType, d.jainFriendly)) {
            throw refuse("diet_violation", d.name + " does not fit a " + u.diet + " diet",
                    Map.of("dishId", d.id, "userDiet", u.diet, "vegType", d.vegType,
                            "jainFriendly", d.jainFriendly));
        }
        Restaurant r = restaurants.findById(d.restaurantId).orElseThrow();
        if (!r.city.equalsIgnoreCase(u.city)) {
            throw refuse("outside_city", r.name + " does not deliver to " + u.city, Map.of("city", r.city));
        }
        if (!catalog.isOpen(r)) {
            throw refuse("restaurant_closed", r.name + " is closed", Map.of("restaurantId", r.id));
        }
    }

    private static ApiException refuse(String code, String message, Map<String, Object> details) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, code, message, details);
    }

    public CartView describe(User u, Cart cart) {
        List<Line> lines = new ArrayList<>();
        int total = 0, prep = 0;
        for (CartItem i : items.findByCartIdOrderById(cart.id)) {
            Dish d = dish(i.dishId);
            lines.add(new Line(d.id, d.name, i.quantity, d.price, d.price * i.quantity));
            total += d.price * i.quantity;
            prep = Math.max(prep, d.prepMinutes);
        }
        if (cart.restaurantId == null) return new CartView(null, null, lines, 0, u.budget, false, 0, 0);
        Restaurant r = restaurants.findById(cart.restaurantId).orElseThrow();
        return new CartView(r.id, r.name, lines, total, u.budget, total > u.budget, prep,
                prep + catalog.travelMinutes(u, r));
    }
}
