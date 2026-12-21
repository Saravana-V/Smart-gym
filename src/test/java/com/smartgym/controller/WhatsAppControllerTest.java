package com.smartgym.controller;

import com.smartgym.service.WhatsAppService;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class WhatsAppControllerTest {
    @Test
    void disabledTestEndpointDoesNotSendMessage() {
        WhatsAppService whatsapp = mock(WhatsAppService.class);
        WhatsAppController controller =
                new WhatsAppController(whatsapp, "919876543210", false);

        ResponseStatusException exception = org.junit.jupiter.api.Assertions.assertThrows(
                ResponseStatusException.class, controller::testSend);

        assertEquals(404, exception.getStatusCode().value());
        verifyNoInteractions(whatsapp);
    }
}
