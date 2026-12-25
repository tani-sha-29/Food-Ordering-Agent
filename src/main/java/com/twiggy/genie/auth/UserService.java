package com.twiggy.genie.auth;

import com.twiggy.genie.domain.*;
import com.twiggy.genie.error.ApiException;
import com.twiggy.genie.guard.Guardrails;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UserService {
    public static final Set<String> DIETS = Set.of("veg", "jain", "eggetarian", "nonveg");
    private final UserRepo users;
    private final CartRepo carts;
    private final EvalTokenRepo evalTokens;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;

    UserService(UserRepo users, CartRepo carts, EvalTokenRepo evalTokens, PasswordEncoder passwords, JwtEncoder jwt) {
        this.users = users;
        this.carts = carts;
        this.evalTokens = evalTokens;
        this.passwords = passwords;
        this.jwt = jwt;
    }

    /** Null fields are left unchanged. */
    public record Profile(String address, String city, Double lat, Double lng, String diet,
                          List<String> allergens, Integer budget) {}

    public User get(Long id) {
        return users.findById(id).orElseThrow(
                () -> new ApiException(HttpStatus.UNAUTHORIZED, "unknown_user", "User no longer exists"));
    }

    public User update(Long id, Profile p) {
        User u = get(id);
        apply(u, p);
        return u;
    }

    private void apply(User u, Profile p) {
        if (p.diet() != null) {
            String diet = p.diet().toLowerCase(Locale.ROOT);
            if (!DIETS.contains(diet)) throw bad("diet must be one of " + DIETS);
            u.diet = diet;
        }
        if (p.budget() != null) {
            if (p.budget() <= 0) throw bad("budget must be positive");
            u.budget = p.budget();
        }
        if (p.allergens() != null) u.allergens = String.join(";", Guardrails.allergenSet(p.allergens()));
        if (p.city() != null && !p.city().isBlank()) u.city = p.city().trim();
        if (p.address() != null) u.address = p.address();
        if (p.lat() != null) u.lat = p.lat();
        if (p.lng() != null) u.lng = p.lng();
    }

    private User create(String email, String password, Profile p) {
        if (p == null || p.city() == null || p.city().isBlank() || p.diet() == null) {
            throw bad("city and diet are required");
        }
        User u = new User();
        u.email = email;
        u.passwordHash = password == null ? null : passwords.encode(password);
        u.budget = 500;
        apply(u, p);
        users.save(u);
        Cart cart = new Cart();
        cart.userId = u.id;
        carts.save(cart);
        return u;
    }

    public String signup(String email, String password, Profile p) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (users.findByEmail(normalized).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "email_taken", "Email already registered");
        }
        return token(create(normalized, password, p).id);
    }

    public String login(String email, String password) {
        return users.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .filter(u -> u.passwordHash != null && passwords.matches(password, u.passwordHash))
                .map(u -> token(u.id))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "bad_credentials",
                        "Wrong email or password"));
    }

    public String evalToken(Profile p) {
        User u = create("eval-" + UUID.randomUUID() + "@eval.local", null, p);
        String token = token(u.id);
        EvalToken record = new EvalToken();
        record.tokenHash = sha256(token);
        record.userId = u.id;
        record.createdAt = Instant.now();
        evalTokens.save(record);
        return token;
    }

    private String token(Long userId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(userId.toString())
                .issuedAt(now).expiresAt(now.plus(Duration.ofDays(7))).build();
        return jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    public static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException bad(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "invalid_profile", message);
    }
}
