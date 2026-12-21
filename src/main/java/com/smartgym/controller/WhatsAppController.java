package com.smartgym.controller;

import com.smartgym.service.WhatsAppService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/whatsapp")
public class WhatsAppController {
    private final WhatsAppService whatsapp;
    private final String testRecipient;
    private final boolean testEnabled;

    public WhatsAppController(WhatsAppService whatsapp,
                              @Value("${gym.whatsapp.test-recipient:}") String testRecipient,
                              @Value("${gym.whatsapp.test-enabled:false}") boolean testEnabled) {
        this.whatsapp = whatsapp;
        this.testRecipient = testRecipient;
        this.testEnabled = testEnabled;
    }

    @PostMapping("/test")
    public Map<String, Object> testSend() {
        if (!testEnabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Live WhatsApp test is disabled");
        }
        if (!whatsapp.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "WhatsApp credentials are not configured");
        }
        if (testRecipient == null || testRecipient.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No test recipient was configured");
        }
        boolean sent = whatsapp.send(testRecipient, "Smart Gym live WhatsApp test");
        if (!sent) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "WhatsApp API rejected or could not deliver the test");
        }
        return Map.of("sent", true, "recipientConfigured", true);
    }
}
