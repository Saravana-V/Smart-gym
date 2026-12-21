package com.smartgym.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WhatsAppServiceTest {
    @Test
    void normalizesTenDigitIndianNumber() {
        WhatsAppService service = new WhatsAppService(new ObjectMapper());
        assertEquals("919876543210", service.normalize("98765-43210"));
    }

    @Test
    void preservesInternationalNumber() {
        WhatsAppService service = new WhatsAppService(new ObjectMapper());
        assertEquals("447700900123", service.normalize("+44 7700 900123"));
    }
}
