package com.twiggy.genie.commerce;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.auth.UserService;
import com.twiggy.genie.domain.*;
import com.twiggy.genie.error.ApiException;
import com.twiggy.genie.guard.Guardrails;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OrderService {
    private final CartService cartService;
    private final UserService users;
    private final DishRepo dishes;
    private final ConfirmationRepo confirmations;
    private final OrderRepo orders;
    private final ObjectMapper json;
    private final long simSeconds;

    OrderService(CartService cartService, UserService users, DishRepo dishes, ConfirmationRepo confirmations,
                 OrderRepo orders, ObjectMapper json,
                 @Value("${app.sim-seconds-per-minute}") long simSeconds) {
        this.cartService = cartService;
        this.users = users;
        this.dishes = dishes;
        this.confirmations = confirmations;
        this.orders = orders;
        this.json = json;
        this.simSeconds = simSeconds;
    }

    public enum Status { PLACED, ACCEPTED, PREPARING, OUT_FOR_DELIVERY, DELIVERED, CANCELLED }
    public record Preview(UUID confirmationId, Instant expiresAt, CartService.CartView cart,
                          boolean requiresExtraConfirmation, String message) {}
    public record OrderView(UUID orderId, Status status, String restaurantId, List<CartService.Line> items,
                            int total, int etaMinutes, Instant placedAt) {}

    public Preview preview(Long userId) {
        Cart cart = cartService.lock(userId);
        CartService.CartView view = validated(userId, cart);
        confirmations.invalidateUnused(userId);
        Confirmation c = new Confirmation();
        c.confirmationId = UUID.randomUUID();
        c.userId = userId;
        c.cartSnapshotHash = hash(view);
        c.total = view.total();
        c.expiresAt = Instant.now().plus(Duration.ofMinutes(5));
        confirmations.save(c);
        boolean extra = view.total() > Guardrails.EXTRA_CONFIRMATION_ABOVE;
        return new Preview(c.confirmationId, c.expiresAt, view, extra, extra
                ? "Total is above ₹2000. Ask the user again, then send confirmedTotal=" + view.total()
                : "Show this to the user and place the order only after they say yes.");
    }

    public OrderView place(Long userId, UUID confirmationId, Integer confirmedTotal) {
        Cart cart = cartService.lock(userId); // lock first: concurrent calls run one at a time
        if (confirmationId == null) throw refuse("confirmation_required", "Call preview_order first");
        Confirmation c = confirmations.findById(confirmationId)
                .filter(x -> x.userId.equals(userId))
                .orElseThrow(() -> refuse("confirmation_invalid", "Unknown or outdated confirmation id"));
        if (c.usedAt != null) throw refuse("confirmation_used", "Confirmation id was already used");
        if (!Instant.now().isBefore(c.expiresAt)) {
            throw refuse("confirmation_expired", "Confirmation expired; preview the order again");
        }
        CartService.CartView view = validated(userId, cart);
        if (!hash(view).equals(c.cartSnapshotHash)) {
            throw refuse("cart_changed", "Cart or prices changed; preview the order again");
        }
        if (view.total() > Guardrails.EXTRA_CONFIRMATION_ABOVE
                && !Integer.valueOf(view.total()).equals(confirmedTotal)) {
            throw refuse("extra_confirmation_required",
                    "Orders above ₹2000 need confirmedTotal=" + view.total() + " after the user agrees again");
        }
        c.usedAt = Instant.now();
        FoodOrder o = new FoodOrder();
        o.id = UUID.randomUUID();
        o.userId = userId;
        o.restaurantId = view.restaurantId();
        o.itemsJson = write(view.items());
        o.total = view.total();
        o.prepMinutes = view.prepMinutes();
        o.etaMinutes = view.etaMinutes();
        o.createdAt = Instant.now();
        orders.save(o);
        cartService.empty(cart);
        return view(o);
    }

    public OrderView track(Long userId, UUID orderId) {
        return view(find(userId, orderId));
    }

    public List<OrderView> history(Long userId) {
        return orders.findByUserIdOrderByCreatedAtDesc(userId).stream().map(this::view).toList();
    }

    public OrderView cancel(Long userId, UUID orderId) {
        cartService.lock(userId);
        FoodOrder o = find(userId, orderId);
        Status s = status(o);
        if (s != Status.PLACED && s != Status.ACCEPTED) {
            throw refuse("cannot_cancel", "Order is " + s + " and can no longer be cancelled");
        }
        o.cancelledAt = Instant.now();
        return view(o);
    }

    /** Derived from timestamps, so it survives restarts and needs no background thread. */
    Status status(FoodOrder o) {
        if (o.cancelledAt != null) return Status.CANCELLED;
        double minutes = Duration.between(o.createdAt, Instant.now()).toMillis() / (1000.0 * simSeconds);
        if (minutes >= o.etaMinutes) return Status.DELIVERED;
        if (minutes >= Math.max(3, o.prepMinutes)) return Status.OUT_FOR_DELIVERY;
        if (minutes >= 2) return Status.PREPARING;
        return minutes >= 1 ? Status.ACCEPTED : Status.PLACED;
    }

    /** Re-runs every guardrail: the profile, menu or opening state may have changed since add. */
    private CartService.CartView validated(Long userId, Cart cart) {
        User u = users.get(userId);
        CartService.CartView view = cartService.describe(u, cart);
        if (view.items().isEmpty()) throw refuse("cart_empty", "The cart is empty");
        view.items().forEach(l -> cartService.check(u, dishes.findById(l.dishId()).orElseThrow()));
        return view;
    }

    private static String hash(CartService.CartView v) {
        return UserService.sha256(v.restaurantId() + "|" + v.items().stream()
                .map(l -> l.dishId() + ":" + l.quantity() + ":" + l.unitPrice())
                .sorted().collect(Collectors.joining(",")));
    }

    private FoodOrder find(Long userId, UUID id) {
        return orders.findByIdAndUserId(id, userId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "order_not_found", "No such order"));
    }

    private OrderView view(FoodOrder o) {
        try {
            return new OrderView(o.id, status(o), o.restaurantId,
                    json.readValue(o.itemsJson, new TypeReference<List<CartService.Line>>() {}),
                    o.total, o.etaMinutes, o.createdAt);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException refuse(String code, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
    }
}
