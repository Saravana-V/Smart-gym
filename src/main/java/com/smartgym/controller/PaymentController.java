package com.smartgym.controller;

import com.smartgym.model.Payment;
import com.smartgym.repository.PaymentRepository;
import com.smartgym.service.NotificationService;
import com.smartgym.service.PaymentService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService service;
    private final PaymentRepository payments;
    private final NotificationService notificationService;

    public PaymentController(PaymentService service, PaymentRepository payments, NotificationService notificationService) {
        this.service = service;
        this.payments = payments;
        this.notificationService = notificationService;
    }

    /** Optional filters: ?memberId=...&status=PAID|PENDING */
    @GetMapping
    public List<Payment> list(@RequestParam(required = false) String memberId,
                              @RequestParam(required = false) String status) {
        return service.list(memberId, status);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Payment create(@RequestBody Payment payment) {
        return service.create(payment);
    }

    /** Body (optional): {"method": "UPI"} */
    @PostMapping("/{id}/pay")
    public Payment markPaid(@PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        String method = body == null ? null : (String) body.get("method");
        BigDecimal amount = null;
        if (body != null && body.get("amount") != null) {
            amount = new BigDecimal(body.get("amount").toString());
        }
        return service.markPaid(id, method, amount);
    }

    /** Receipt data (the frontend turns it into a printable page). */
    @GetMapping("/{id}/receipt")
    public Map<String, Object> receipt(@PathVariable String id) {
        Payment p = payments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (!Payment.PAID.equals(p.status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A receipt is only available for paid payments");
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("gymName", notificationService.settings().gymName);
        r.put("receiptNo", p.receiptNo);
        r.put("memberName", p.memberName);
        r.put("amount", p.amount);
        r.put("method", p.method);
        r.put("paidDate", p.paidDate);
        r.put("note", p.note);
        return r;
    }
}
