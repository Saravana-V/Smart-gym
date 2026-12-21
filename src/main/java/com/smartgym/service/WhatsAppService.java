package com.smartgym.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Sends WhatsApp messages through the WhatsApp Business Cloud API (Meta).
 * Stays switched off until gym.whatsapp.enabled=true and the credentials are set,
 * so the rest of the app works without it.
 *
 * Note: Meta only allows free-text messages inside a 24-hour customer-service window.
 * For reminders sent outside it you must create approved message templates in Meta Business
 * Manager and switch the payload below to a "template" message.
 */
@Service
public class WhatsAppService {
    private static final Logger log = LoggerFactory.getLogger(WhatsAppService.class);

    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Value("${gym.whatsapp.enabled:false}")
    private boolean enabled;
    @Value("${gym.whatsapp.phone-number-id:}")
    private String phoneNumberId;
    @Value("${gym.whatsapp.access-token:}")
    private String accessToken;
    @Value("${gym.whatsapp.default-country-code:91}")
    private String defaultCountryCode;
    @Value("${gym.whatsapp.template-name:}")
    private String templateName;
    @Value("${gym.whatsapp.template-language:en}")
    private String templateLanguage;

    public WhatsAppService(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public boolean isConfigured() {
        return enabled && !phoneNumberId.isBlank() && !accessToken.isBlank();
    }

    /** Returns true if the API accepted the message. */
    public boolean send(String phone, String text) {
        if (!isConfigured()) {
            log.info("WhatsApp not configured - skipped message to {}", phone);
            return false;
        }
        try {
            ObjectNode body = mapper.createObjectNode();
            body.put("messaging_product", "whatsapp");
            body.put("to", normalize(phone));
            if (templateName != null && !templateName.isBlank()) {
                body.put("type", "template");
                ObjectNode template = body.putObject("template");
                template.put("name", templateName);
                template.putObject("language").put("code",
                        templateLanguage == null || templateLanguage.isBlank() ? "en" : templateLanguage);
            } else {
                body.put("type", "text");
                body.putObject("text").put("body", text);
            }

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://graph.facebook.com/v20.0/" + phoneNumberId + "/messages"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            boolean ok = response.statusCode() >= 200 && response.statusCode() < 300;
            if (!ok) log.warn("WhatsApp API returned {}: {}", response.statusCode(), response.body());
            return ok;
        } catch (Exception e) {
            log.warn("WhatsApp send failed: {}", e.getMessage());
            return false;
        }
    }

    /** Digits only, with the default country code added to 10-digit numbers. */
    String normalize(String phone) {
        String digits = phone == null ? "" : phone.replaceAll("[^0-9]", "");
        if (digits.length() == 10) {
            String countryCode = defaultCountryCode == null || defaultCountryCode.isBlank()
                    ? "91" : defaultCountryCode.replaceAll("[^0-9]", "");
            digits = countryCode + digits;
        }
        return digits;
    }
}
