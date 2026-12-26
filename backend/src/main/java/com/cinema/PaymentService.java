package com.cinema;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentService {

    private final JdbcClient db;

    public PaymentService(JdbcClient db) {
        this.db = db;
    }

    private static final List<String> METHODS = List.of(
            "UPI",
            "DEBIT_CARD",
            "CREDIT_CARD",
            "NET_BANKING",
            "WALLET"
    );

    // Converts a display ID such as BK16 into the database ID 16.
    private long parseBookingId(String bookingId) {

        if (bookingId == null || bookingId.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Booking ID is required"
            );
        }

        String value = bookingId.trim().toUpperCase();

        if (value.startsWith("BK")) {
            value = value.substring(2);
        }

        try {
            long id = Long.parseLong(value);

            if (id <= 0) {
                throw new NumberFormatException();
            }

            return id;

        } catch (NumberFormatException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid booking ID: " + bookingId
            );
        }
    }

    @Transactional
    public Map<String, Object> createPayment(
            String bookingId,
            double amount,
            String paymentMethod) {

        long databaseBookingId = parseBookingId(bookingId);

        if (!Double.isFinite(amount) || amount <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid payment amount"
            );
        }

        if (paymentMethod == null ||
                !METHODS.contains(paymentMethod.trim().toUpperCase())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid payment method"
            );
        }

        List<Map<String, Object>> bookings = db.sql("""
                SELECT id, status
                FROM bookings
                WHERE id = ?
                FOR UPDATE
                """)
                .param(databaseBookingId)
                .query()
                .listOfRows();

        if (bookings.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Booking not found"
            );
        }

        String bookingStatus =
                String.valueOf(bookings.get(0).get("status"));

        if (!"CONFIRMED".equalsIgnoreCase(bookingStatus)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Booking is not available for payment"
            );
        }

        String method = paymentMethod.trim().toUpperCase();

        String transactionId = "DEMO-" +
                UUID.randomUUID()
                        .toString()
                        .replace("-", "")
                        .substring(0, 12)
                        .toUpperCase();

        db.sql("""
                UPDATE bookings
                SET status = 'PENDING_PAYMENT'
                WHERE id = ?
                """)
                .param(databaseBookingId)
                .update();

        db.sql("""
                INSERT INTO payments
                    (booking_id, transaction_id, payment_method, amount, status)
                VALUES (?, ?, ?, ?, 'PENDING')
                """)
                .param(databaseBookingId)
                .param(transactionId)
                .param(method)
                .param(amount)
                .update();

        return Map.of(
                "message", "Demo payment created",
                "bookingId", "BK" + databaseBookingId,
                "transactionId", transactionId,
                "amount", amount,
                "paymentMethod", method,
                "status", "PENDING"
        );
    }

    @Transactional
    public Map<String, Object> simulatePayment(
            String transactionId,
            String result) {

        if (transactionId == null ||
                transactionId.isBlank() ||
                result == null ||
                !(result.equalsIgnoreCase("SUCCESS") ||
                        result.equalsIgnoreCase("FAILED"))) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid payment request"
            );
        }

        List<Map<String, Object>> payments = db.sql("""
                SELECT id, booking_id, amount, status
                FROM payments
                WHERE transaction_id = ?
                FOR UPDATE
                """)
                .param(transactionId)
                .query()
                .listOfRows();

        if (payments.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Payment not found"
            );
        }

        Map<String, Object> payment = payments.get(0);

        if (!"PENDING".equalsIgnoreCase(
                String.valueOf(payment.get("status")))) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Payment already processed"
            );
        }

        long bookingId =
                ((Number) payment.get("booking_id")).longValue();

        String status = result.trim().toUpperCase();

        int changed = db.sql("""
                UPDATE payments
                SET status = ?
                WHERE transaction_id = ?
                AND status = 'PENDING'
                """)
                .param(status)
                .param(transactionId)
                .update();

        if (changed != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Payment already processed"
            );
        }

        if ("SUCCESS".equals(status)) {

            int updated = db.sql("""
                    UPDATE bookings
                    SET status = 'CONFIRMED'
                    WHERE id = ?
                    AND status = 'PENDING_PAYMENT'
                    """)
                    .param(bookingId)
                    .update();

            if (updated != 1) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Booking cannot be confirmed"
                );
            }

        } else {

            int updated = db.sql("""
                    UPDATE bookings
                    SET status = 'CANCELLED'
                    WHERE id = ?
                    AND status = 'PENDING_PAYMENT'
                    """)
                    .param(bookingId)
                    .update();

            if (updated != 1) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Booking cannot be cancelled"
                );
            }

            db.sql("""
                    UPDATE seats
                    SET booking_id = NULL
                    WHERE booking_id = ?
                    """)
                    .param(bookingId)
                    .update();
        }

        return Map.of(
                "message", "SUCCESS".equals(status)
                        ? "Demo payment successful"
                        : "Demo payment failed",
                "transactionId", transactionId,
                "bookingId", "BK" + bookingId,
                "amount", payment.get("amount"),
                "paymentStatus", status,
                "bookingStatus", "SUCCESS".equals(status)
                        ? "CONFIRMED"
                        : "CANCELLED"
        );
    }

    public Map<String, Object> getPayment(String transactionId) {

        List<Map<String, Object>> payments = db.sql("""
                SELECT id,
                       CONCAT('BK', booking_id) AS bookingId,
                       transaction_id AS transactionId,
                       payment_method AS paymentMethod,
                       amount,
                       status,
                       created_at AS createdAt
                FROM payments
                WHERE transaction_id = ?
                """)
                .param(transactionId)
                .query()
                .listOfRows();

        if (payments.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Payment not found"
            );
        }

        return payments.get(0);
    }
}