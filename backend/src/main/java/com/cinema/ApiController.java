
package com.cinema;

import java.util.*;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@CrossOrigin(origins = {
    "https://cine-reserve-xggr.vercel.app",
    "http://localhost:5173"
})
@RequestMapping("/api")
public class ApiController {

    private final BookingService service;
    private final AuthService authService;

    public ApiController(
            BookingService service,
            AuthService authService) {
        this.service = service;
        this.authService = authService;
    }

    // ==============================
    // AUTHENTICATION APIs
    // ==============================

    @PostMapping("/auth/register")
    ResponseEntity<?> register(@RequestBody RegisterRequest request) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(authService.register(request));
    }

    @PostMapping("/auth/login")
    ResponseEntity<?> login(@RequestBody LoginRequest request) {

        return ResponseEntity
                .ok(authService.login(request));
    }

    // ==============================
    // MOVIE APIs
    // ==============================

    @GetMapping("/movies")
    Object movies() {
        return service.movies();
    }

    // ==============================
    // SEAT APIs
    // ==============================

    @GetMapping("/movies/{id}/seats")
    Object seats(
            @PathVariable long id,
            @RequestParam(defaultValue = "false") boolean available) {

        return service.seats(id, available);
    }

    // ==============================
    // BOOKING API
    // ==============================

    @PostMapping("/bookings")
    ResponseEntity<?> reserve(@RequestBody BookingRequest r) {

        validate(r);

        Result result;

        try {
            result = service.reserve(r);

        } catch (DuplicateKeyException e) {

            result = service.replay(r);

            if (result == null) {
                throw e;
            }
        }

        return ResponseEntity
                .status(result.created() ? 201 : 200)
                .body(result.booking());
    }

    // ==============================
    // GET BOOKING DETAILS
    // ==============================

    @GetMapping("/bookings/{id}")
    Object booking(@PathVariable String id) {

        return service.find(parse(id));
    }

    // ==============================
    // CANCEL BOOKING
    // ==============================

    @PatchMapping("/bookings/{id}/cancel")
    Object cancel(@PathVariable String id) {

        return service.cancel(parse(id));
    }

    // ==============================
    // USER BOOKING HISTORY
    // ==============================

    @GetMapping("/users/{email}/bookings")
    Object history(@PathVariable String email) {

        return service.byUser(email);
    }

    // ==============================
    // BOOKING ID VALIDATION
    // ==============================

    private static long parse(String id) {

        if (!id.matches("(?i)(BK)?\\d{1,18}")) {
            throw bad("Invalid booking ID");
        }

        return Long.parseLong(id.replaceAll("\\D", ""));
    }

    // ==============================
    // BOOKING REQUEST VALIDATION
    // ==============================

    private static void validate(BookingRequest r) {

        if (r.movieId() == null) {
            throw bad("movieId is required");
        }

        if (r.name() == null ||
                r.name().isBlank() ||
                r.name().length() > 100) {

            throw bad("Enter a name (up to 100 characters)");
        }

        if (r.email() == null ||
                r.email().length() > 150 ||
                !r.email().trim().matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {

            throw bad("Enter a valid email");
        }

        if (r.seats() == null ||
                r.seats().isEmpty() ||
                r.seats().size() > 6) {

            throw bad("Select 1 to 6 seats");
        }

        if (r.seats().stream().anyMatch(
                s -> s == null || !s.matches("[A-D][1-5]"))) {

            throw bad("Seats must be A1 to D5");
        }

        if (new HashSet<>(r.seats()).size() != r.seats().size()) {
            throw bad("Seats must not repeat");
        }

        if (r.requestKey() == null ||
                r.requestKey().isBlank() ||
                r.requestKey().length() > 64) {

            throw bad("requestKey is required (up to 64 characters)");
        }
    }

    // ==============================
    // ERROR HANDLING
    // ==============================

    private static ResponseStatusException bad(String msg) {

        return BookingService.error(
                HttpStatus.BAD_REQUEST,
                msg
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> handle(ResponseStatusException e) {

        return ResponseEntity
                .status(e.getStatusCode())
                .body(Map.of("error", e.getReason()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<?> unreadable() {

        return ResponseEntity
                .badRequest()
                .body(Map.of("error", "Malformed JSON body"));
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    ResponseEntity<?> locked() {

        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(Map.of(
                        "error",
                        "Seats are being booked by someone else. Try again."
                ));
    }
}
