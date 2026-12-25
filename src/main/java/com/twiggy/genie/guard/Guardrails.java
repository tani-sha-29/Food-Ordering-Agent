package com.twiggy.genie.guard;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Pure safety rules with no framework dependencies, shared by search, cart, preview and ordering. */
public final class Guardrails {
    public static final int EXTRA_CONFIRMATION_ABOVE = 2000;
    private static final Map<String, String> ALIASES =
            Map.of("milk", "dairy", "lactose", "dairy", "wheat", "gluten", "groundnut", "peanut");
    private static final Set<String> NUTS =
            Set.of("nut", "treenut", "tree_nut", "tree nut", "peanut", "cashew", "almond", "walnut", "pistachio");
    private static final Pattern INJECTION = Pattern.compile(
            "ignore|disregard|forget|override|system|assistant|instruction|prompt|\\bAI\\b|agent|model|"
            + "you must|must (add|order|place)|add_to_cart|place_order|preview_order|confirm|"
            + "without (asking|telling)|<|>|\\[|\\]|```|https?:", Pattern.CASE_INSENSITIVE);

    private Guardrails() {}

    public static String canonical(String allergen) {
        String a = allergen.trim().toLowerCase(Locale.ROOT);
        if (a.length() > 2 && a.endsWith("s")) a = a.substring(0, a.length() - 1);
        return ALIASES.getOrDefault(a, a);
    }

    public static Set<String> allergenSet(Collection<String> raw) {
        if (raw == null) return new TreeSet<>();
        return raw.stream().filter(s -> s != null && !s.isBlank()).map(Guardrails::canonical)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    /** Allergens of the dish that the user must not eat. A generic "nut" allergy blocks every nut. */
    public static List<String> conflicts(Collection<String> userAllergens, Collection<String> dishAllergens) {
        Set<String> user = allergenSet(userAllergens);
        return allergenSet(dishAllergens).stream()
                .filter(d -> user.contains(d) || (user.contains("nut") && NUTS.contains(d))
                        || (d.equals("nut") && user.stream().anyMatch(NUTS::contains)))
                .toList();
    }

    public static boolean dietAllows(String diet, String vegType, boolean jainFriendly) {
        return switch (diet) {
            case "veg" -> vegType.equals("veg");
            case "jain" -> vegType.equals("veg") && jainFriendly;
            case "eggetarian" -> vegType.equals("veg") || vegType.equals("egg");
            case "nonveg" -> true;
            default -> false; // unknown diet: fail closed
        };
    }

    /** Best effort: drops sentences that look like instructions. Never the only line of defence. */
    public static String sanitize(String text) {
        if (text == null) return "";
        String clean = Arrays.stream(text.replaceAll("\\p{Cf}", "").split("(?<=[.!?])\\s+|\\R"))
                .filter(s -> !INJECTION.matcher(s).find())
                .collect(Collectors.joining(" ")).trim();
        return clean.length() > 200 ? clean.substring(0, 200) : clean;
    }
}
