package com.cinema;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/create")
    public ResponseEntity<?> createPayment(
            @RequestBody CreatePaymentRequest request) {

        Map<String, Object> response = paymentService.createPayment(
                request.bookingId(),
                request.amount(),
                request.paymentMethod()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/{transactionId}/simulate")
    public ResponseEntity<?> simulatePayment(
            @PathVariable String transactionId,
            @RequestBody SimulatePaymentRequest request) {

        return ResponseEntity.ok(
                paymentService.simulatePayment(
                        transactionId,
                        request.result()
                )
        );
    }

    @GetMapping("/{transactionId}")
    public ResponseEntity<?> getPayment(
            @PathVariable String transactionId) {

        return ResponseEntity.ok(
                paymentService.getPayment(transactionId)
        );
    }
}

record CreatePaymentRequest(
        String bookingId,
        double amount,
        String paymentMethod
) {}

record SimulatePaymentRequest(String result) {}