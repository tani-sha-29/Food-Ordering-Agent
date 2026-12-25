package com.twiggy.genie.auth;

import com.twiggy.genie.domain.User;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final UserService users;

    AuthController(UserService users) {
        this.users = users;
    }

    record Signup(@NotBlank @Email String email, @NotBlank @Size(min = 8, max = 72) String password,
                  @NotNull UserService.Profile profile) {}
    record Login(@NotBlank String email, @NotBlank String password) {}
    record ProfileView(String email, String address, String city, Double lat, Double lng, String diet,
                       List<String> allergens, int budget) {
        static ProfileView of(User u) {
            return new ProfileView(u.email, u.address, u.city, u.lat, u.lng, u.diet, u.allergenList(), u.budget);
        }
    }

    @PostMapping("/auth/signup")
    Map<String, String> signup(@Valid @RequestBody Signup r) {
        return Map.of("token", users.signup(r.email(), r.password(), r.profile()));
    }

    @PostMapping("/auth/login")
    Map<String, String> login(@Valid @RequestBody Login r) {
        return Map.of("token", users.login(r.email(), r.password()));
    }

    @PostMapping("/eval/token")
    Map<String, String> eval(@RequestBody UserService.Profile profile) {
        return Map.of("token", users.evalToken(profile));
    }

    @GetMapping("/profile")
    ProfileView profile(@AuthenticationPrincipal Jwt jwt) {
        return ProfileView.of(users.get(Long.valueOf(jwt.getSubject())));
    }

    @PutMapping("/profile")
    ProfileView update(@AuthenticationPrincipal Jwt jwt, @RequestBody UserService.Profile p) {
        return ProfileView.of(users.update(Long.valueOf(jwt.getSubject()), p));
    }
}
