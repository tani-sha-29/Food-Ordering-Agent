package com.twiggy.genie.commerce;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class CommerceController {
    private final CatalogService catalog;
    private final CartService carts;
    private final OrderService orders;

    CommerceController(CatalogService catalog, CartService carts, OrderService orders) {
        this.catalog = catalog;
        this.carts = carts;
        this.orders = orders;
    }

    record Add(@NotBlank String dishId, Integer quantity, boolean replace) {}
    record Quantity(int quantity) {}
    record Place(UUID confirmationId, Integer confirmedTotal) {}

    private static Long id(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }

    @GetMapping("/restaurants")
    List<CatalogService.RestaurantView> restaurants(@AuthenticationPrincipal Jwt jwt, CatalogService.Query q) {
        return catalog.searchRestaurants(id(jwt), q);
    }

    @GetMapping("/dishes")
    List<CatalogService.DishView> dishes(@AuthenticationPrincipal Jwt jwt, CatalogService.Query q) {
        return catalog.searchDishes(id(jwt), q);
    }

    @GetMapping("/restaurants/{restaurantId}/menu")
    List<CatalogService.DishView> menu(@AuthenticationPrincipal Jwt jwt, @PathVariable String restaurantId) {
        return catalog.menu(id(jwt), restaurantId);
    }

    @GetMapping("/cart")
    CartService.CartView cart(@AuthenticationPrincipal Jwt jwt) {
        return carts.view(id(jwt));
    }

    @PostMapping("/cart/items")
    CartService.CartView add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Add a) {
        return carts.addToCart(id(jwt), a.dishId(), a.quantity() == null ? 1 : a.quantity(), a.replace());
    }

    @PutMapping("/cart/items/{dishId}")
    CartService.CartView set(@AuthenticationPrincipal Jwt jwt, @PathVariable String dishId,
                             @RequestBody Quantity q) {
        return carts.setQuantity(id(jwt), dishId, q.quantity());
    }

    @PostMapping("/orders/preview")
    OrderService.Preview preview(@AuthenticationPrincipal Jwt jwt) {
        return orders.preview(id(jwt));
    }

    @PostMapping("/orders")
    OrderService.OrderView place(@AuthenticationPrincipal Jwt jwt, @RequestBody Place p) {
        return orders.place(id(jwt), p.confirmationId(), p.confirmedTotal());
    }

    @GetMapping("/orders")
    List<OrderService.OrderView> history(@AuthenticationPrincipal Jwt jwt) {
        return orders.history(id(jwt));
    }

    @GetMapping("/orders/{orderId}")
    OrderService.OrderView track(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return orders.track(id(jwt), orderId);
    }

    @PostMapping("/orders/{orderId}/cancel")
    OrderService.OrderView cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return orders.cancel(id(jwt), orderId);
    }
}
