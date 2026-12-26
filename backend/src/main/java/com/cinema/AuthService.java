
package com.cinema;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

record RegisterRequest(String name, String email, String password) {}

record LoginRequest(String email, String password) {}

@Service
public class AuthService {

    private final JdbcClient db;

    private final BCryptPasswordEncoder encoder =
            new BCryptPasswordEncoder();

    public AuthService(JdbcClient db) {
        this.db = db;
    }

    // USER REGISTRATION
    public Map<String, Object> register(RegisterRequest request) {

        if (request == null ||
                request.name() == null ||
                request.name().isBlank()) {
            throw error("Name is required");
        }

        if (request.email() == null ||
                !request.email().trim().matches(
                        "[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw error("Enter a valid email");
        }

        if (request.password() == null ||
                request.password().length() < 8) {
            throw error("Password must contain at least 8 characters");
        }

        String name = request.name().trim();
        String email = request.email().trim().toLowerCase();

        String hashedPassword = encoder.encode(request.password());

        try {
            db.sql("""
                INSERT INTO users (name, email, password_hash)
                VALUES (?, ?, ?)
            """)
                    .params(name, email, hashedPassword)
                    .update();

        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Email is already registered"
            );
        }

        return Map.of(
                "message", "Registration successful",
                "name", name,
                "email", email
        );
    }

    // USER LOGIN
    public Map<String, Object> login(LoginRequest request) {

        if (request == null ||
                request.email() == null ||
                request.email().isBlank() ||
                request.password() == null ||
                request.password().isBlank()) {

            throw error("Email and password are required");
        }

        String email = request.email().trim().toLowerCase();

        List<Map<String, Object>> users = db.sql("""
            SELECT id, name, email, password_hash
            FROM users
            WHERE email = ?
        """)
                .param(email)
                .query((rs, rowNum) -> {
                    Map<String, Object> row = new HashMap<>();

                    row.put("id", rs.getObject("id"));
                    row.put("name", rs.getString("name"));
                    row.put("email", rs.getString("email"));
                    row.put("password_hash", rs.getString("password_hash"));

                    return row;
                })
                .list();

        if (users.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid email or password"
            );
        }

        Map<String, Object> details = users.get(0);

        String hashedPassword =
                (String) details.get("password_hash");

        if (hashedPassword == null ||
                !encoder.matches(request.password(), hashedPassword)) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid email or password"
            );
        }

        return Map.of(
                "message", "Login successful",
                "id", details.get("id"),
                "name", details.get("name"),
                "email", details.get("email")
        );
    }

    // COMMON ERROR HANDLER
    private ResponseStatusException error(String message) {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                message
        );
    }
}
