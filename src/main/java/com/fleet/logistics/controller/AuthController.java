package com.fleet.logistics.controller;

import com.fleet.logistics.model.User;
import com.fleet.logistics.repository.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;

    public AuthController(UserRepository userRepository) {
        this.userRepository = userRepository;
        // Tengeneza akaunti ya Admin ya majaribio kama haipo
        if (userRepository.findByUsername("admin").isEmpty()) {
            userRepository.save(new User("admin", "admin123", "Msimamizi Mkuu", "ADMIN"));
        }
        if (userRepository.findByUsername("driver").isEmpty()) {
            userRepository.save(new User("driver", "driver123", "Dereva Mkuu", "DRIVER"));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody Map<String, String> body) {
        String username = body.getOrDefault("username", "").trim();
        String password = body.getOrDefault("password", "").trim();
        String fullName = body.getOrDefault("fullName", "").trim();

        if (username.isEmpty() || password.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Jaza username na password."));
        }
        if (userRepository.findByUsername(username).isPresent()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Username hii tayari ipo."));
        }

        User user = userRepository.save(new User(username, password, fullName.isEmpty() ? username : fullName, "CUSTOMER"));
        return ResponseEntity.ok(Map.of(
                "username", user.getUsername(),
                "fullName", user.getFullName(),
                "role", user.getRole()
        ));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body) {
        String username = body.getOrDefault("username", "").trim();
        String password = body.getOrDefault("password", "").trim();

        return userRepository.findByUsername(username)
                .filter(u -> u.getPassword().equals(password))
                .<ResponseEntity<?>>map(u -> ResponseEntity.ok(Map.of(
                        "username", u.getUsername(),
                        "fullName", u.getFullName(),
                        "role", u.getRole()
                )))
                .orElseGet(() -> ResponseEntity.status(401).body(Map.of("error", "Username au password si sahihi.")));
    }
}
