package com.twiggy.genie.seed;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.guard.Guardrails;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Idempotent: existing ids are skipped, so running it twice is harmless. */
@Component
@ConditionalOnProperty(name = "app.seed", havingValue = "true")
public class SeedRunner implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(SeedRunner.class);
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final String dataDir;

    SeedRunner(JdbcTemplate jdbc, ObjectMapper json, @Value("${app.data-dir}") String dataDir) {
        this.jdbc = jdbc;
        this.json = json;
        this.dataDir = dataDir;
    }

    @Override
    @Transactional
    public void run(String... args) throws IOException {
        List<Object[]> restaurants = new ArrayList<>();
        for (JsonNode r : read("restaurants.json")) {
            restaurants.add(new Object[] {text(r, "id"), text(r, "name"), text(r, "city"), text(r, "cuisine"),
                    r.path("description").asText(""), r.required("lat").asDouble(),
                    r.required("lng").asDouble(), r.required("rating").asDouble(),
                    r.path("open_hours").asText(null), r.required("is_open").asBoolean(),
                    r.required("price_band").asInt()});
        }
        jdbc.batchUpdate("INSERT INTO restaurants (id,name,city,cuisine,description,lat,lng,rating,open_hours,"
                + "is_open,price_band) VALUES (?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT (id) DO NOTHING", restaurants);

        Set<String> vocabulary = new TreeSet<>();
        List<Object[]> dishes = new ArrayList<>();
        for (JsonNode d : read("dishes.json")) {
            List<String> raw = new ArrayList<>();
            d.required("allergens").forEach(a -> raw.add(a.asText()));
            Set<String> allergens = Guardrails.allergenSet(raw);
            vocabulary.addAll(allergens);
            dishes.add(new Object[] {text(d, "id"), text(d, "restaurant_id"), text(d, "name"),
                    text(d, "veg_type"), d.required("jain_friendly").asBoolean(),
                    d.required("spice_level").asInt(), String.join(";", allergens),
                    d.required("price").asInt(), d.required("prep_minutes").asInt(),
                    d.required("rating").asDouble()});
        }
        jdbc.batchUpdate("INSERT INTO menu_items (id,restaurant_id,name,veg_type,jain_friendly,spice_level,"
                + "allergens,price,prep_minutes,rating) VALUES (?,?,?,?,?,?,?,?,?,?) "
                + "ON CONFLICT (id) DO NOTHING", dishes);
        log.info("Seeded {} restaurants, {} dishes. Allergen values: {}",
                restaurants.size(), dishes.size(), vocabulary);
    }

    private static String text(JsonNode n, String field) {
        return n.required(field).asText();
    }

    private JsonNode read(String file) throws IOException {
        Resource resource = dataDir.isBlank()
                ? new ClassPathResource("data/" + file) : new FileSystemResource(dataDir + "/" + file);
        try (InputStream in = resource.getInputStream()) {
            return json.readTree(in);
        }
    }
}
