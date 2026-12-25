package com.twiggy.genie.commerce;

import com.twiggy.genie.auth.UserService;
import com.twiggy.genie.domain.*;
import com.twiggy.genie.error.ApiException;
import com.twiggy.genie.guard.Guardrails;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CatalogService {
    private final RestaurantRepo restaurants;
    private final DishRepo dishes;
    private final UserService users;
    private final boolean enforceHours;

    CatalogService(RestaurantRepo restaurants, DishRepo dishes, UserService users,
                   @Value("${app.enforce-open-hours}") boolean enforceHours) {
        this.restaurants = restaurants;
        this.dishes = dishes;
        this.users = users;
        this.enforceHours = enforceHours;
    }

    public record Query(String q, String cuisine, String diet, Double minRating, Integer maxPrice,
                        Integer maxPriceBand, Integer maxEtaMinutes, Integer minSpice, Integer maxSpice,
                        Integer limit) {}
    public record RestaurantView(String id, String name, String city, String cuisine, String description,
                                 double rating, int priceBand, boolean open, int etaMinutes) {}
    public record DishView(String id, String restaurantId, String restaurantName, String name, String vegType,
                           boolean jainFriendly, int spiceLevel, List<String> allergens, int price,
                           int prepMinutes, int etaMinutes, double rating, boolean open) {}

    public boolean isOpen(Restaurant r) {
        if (!r.isOpen) return false;
        if (!enforceHours || r.openHours == null) return true;
        String[] p = r.openHours.split("-");
        LocalTime from = LocalTime.parse(p[0]), to = LocalTime.parse(p[1].equals("24:00") ? "23:59" : p[1]);
        LocalTime now = LocalTime.now(ZoneId.of("Asia/Kolkata"));
        return from.isBefore(to) ? !now.isBefore(from) && now.isBefore(to)
                : !now.isBefore(from) || now.isBefore(to);
    }

    /** Haversine distance at 20 km/h. Without user coordinates, uses the city's restaurant centroid. */
    public int travelMinutes(User u, Restaurant r) {
        double lat, lng;
        if (u.lat != null && u.lng != null) {
            lat = u.lat;
            lng = u.lng;
        } else {
            List<Restaurant> city = restaurants.findByCityIgnoreCase(u.city);
            lat = city.stream().mapToDouble(x -> x.lat).average().orElse(r.lat);
            lng = city.stream().mapToDouble(x -> x.lng).average().orElse(r.lng);
        }
        double dLat = Math.toRadians(r.lat - lat), dLng = Math.toRadians(r.lng - lng);
        double a = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(Math.toRadians(lat))
                * Math.cos(Math.toRadians(r.lat)) * Math.pow(Math.sin(dLng / 2), 2);
        double km = 6371 * 2 * Math.asin(Math.sqrt(a));
        return (int) Math.ceil(km * 3);
    }

    private RestaurantView view(User u, Restaurant r, int prep) {
        return new RestaurantView(r.id, r.name, r.city, r.cuisine, Guardrails.sanitize(r.description),
                r.rating, r.priceBand, isOpen(r), prep + travelMinutes(u, r));
    }

    private DishView view(Dish d, Restaurant r, int travel) {
        return new DishView(d.id, r.id, r.name, d.name, d.vegType, d.jainFriendly, d.spiceLevel,
                d.allergenList(), d.price, d.prepMinutes, d.prepMinutes + travel, d.rating, isOpen(r));
    }

    /** The profile's diet and allergens always apply; a requested diet can only narrow further. */
    private boolean safe(User u, Dish d, String requestedDiet) {
        return Guardrails.dietAllows(u.diet, d.vegType, d.jainFriendly)
                && (requestedDiet == null || Guardrails.dietAllows(requestedDiet, d.vegType, d.jainFriendly))
                && Guardrails.conflicts(u.allergenList(), d.allergenList()).isEmpty();
    }

    private static boolean contains(String text, String part) {
        return part == null || text.toLowerCase(Locale.ROOT).contains(part.toLowerCase(Locale.ROOT));
    }

    private static int limit(Query q) {
        return q.limit() == null ? 20 : Math.max(1, Math.min(q.limit(), 50));
    }

    private Map<String, Restaurant> openInCity(User u, Query q) {
        return restaurants.findByCityIgnoreCase(u.city).stream()
                .filter(this::isOpen)
                .filter(r -> contains(r.cuisine, q.cuisine()))
                .filter(r -> q.maxPriceBand() == null || r.priceBand <= q.maxPriceBand())
                .collect(Collectors.toMap(r -> r.id, Function.identity()));
    }

    public List<DishView> searchDishes(Long userId, Query q) {
        User u = users.get(userId);
        Map<String, Restaurant> open = openInCity(u, q);
        Map<String, Integer> travel = open.values().stream()
                .collect(Collectors.toMap(r -> r.id, r -> travelMinutes(u, r)));
        return dishes.findByRestaurantIdIn(open.keySet()).stream()
                .filter(d -> safe(u, d, q.diet()) && contains(d.name, q.q()))
                .filter(d -> q.maxPrice() == null || d.price <= q.maxPrice())
                .filter(d -> q.minRating() == null || d.rating >= q.minRating())
                .filter(d -> q.minSpice() == null || d.spiceLevel >= q.minSpice())
                .filter(d -> q.maxSpice() == null || d.spiceLevel <= q.maxSpice())
                .map(d -> view(d, open.get(d.restaurantId), travel.get(d.restaurantId)))
                .filter(v -> q.maxEtaMinutes() == null || v.etaMinutes() <= q.maxEtaMinutes())
                .sorted(Comparator.comparingDouble(DishView::rating).reversed().thenComparingInt(DishView::price))
                .limit(limit(q)).toList();
    }

    /** A restaurant matches if at least one safe dish satisfies the dish-level filters. */
    public List<RestaurantView> searchRestaurants(Long userId, Query q) {
        User u = users.get(userId);
        Map<String, Restaurant> open = openInCity(u, q);
        Map<String, List<Dish>> menu = dishes.findByRestaurantIdIn(open.keySet()).stream()
                .filter(d -> safe(u, d, q.diet()) && contains(d.name, q.q()))
                .filter(d -> q.maxPrice() == null || d.price <= q.maxPrice())
                .filter(d -> q.minSpice() == null || d.spiceLevel >= q.minSpice())
                .filter(d -> q.maxSpice() == null || d.spiceLevel <= q.maxSpice())
                .collect(Collectors.groupingBy(d -> d.restaurantId));
        return menu.entrySet().stream()
                .map(e -> view(u, open.get(e.getKey()),
                        e.getValue().stream().mapToInt(d -> d.prepMinutes).min().orElse(0)))
                .filter(v -> q.minRating() == null || v.rating() >= q.minRating())
                .filter(v -> q.maxEtaMinutes() == null || v.etaMinutes() <= q.maxEtaMinutes())
                .sorted(Comparator.comparingDouble(RestaurantView::rating).reversed())
                .limit(limit(q)).toList();
    }

    public List<DishView> menu(Long userId, String restaurantId) {
        User u = users.get(userId);
        Restaurant r = restaurants.findById(restaurantId).orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "restaurant_not_found", "No such restaurant"));
        int travel = travelMinutes(u, r);
        // Full menu (with allergens) so clients can explain exclusions; the cart enforces the rules.
        return dishes.findByRestaurantId(r.id).stream().sorted(Comparator.comparing(d -> d.id))
                .map(d -> view(d, r, travel)).toList();
    }
}
