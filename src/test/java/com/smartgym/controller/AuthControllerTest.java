package com.smartgym.controller;

import com.smartgym.model.AdminUser;
import com.smartgym.repository.AdminUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthControllerTest {
    @Test
    void setupCreatesBcryptAdminWhenNoAdminExists() {
        AdminUserRepository users = mock(AdminUserRepository.class);
        AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
        PasswordEncoder encoder = new BCryptPasswordEncoder();
        when(users.count()).thenReturn(0L);
        when(users.save(any(AdminUser.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AuthController controller = new AuthController(users, encoder, authenticationManager, "setup-secret");
        AuthController.SetupRequest request = new AuthController.SetupRequest();
        request.username = "manager";
        request.password = "a-secure-password";

        var response = controller.setup("setup-secret", request);
        assertEquals("manager", response.get("username"));
        assertEquals(true, response.get("created"));

        verify(users).save(argThat(admin ->
                admin.username.equals("manager")
                        && !admin.passwordHash.equals("a-secure-password")
                        && encoder.matches("a-secure-password", admin.passwordHash)));
    }

    @Test
    void setupRejectsWrongSetupToken() {
        AdminUserRepository users = mock(AdminUserRepository.class);
        AuthController controller = new AuthController(users, new BCryptPasswordEncoder(),
                mock(AuthenticationManager.class), "setup-secret");
        AuthController.SetupRequest request = new AuthController.SetupRequest();
        request.username = "manager";
        request.password = "a-secure-password";

        assertThrows(ResponseStatusException.class, () -> controller.setup("wrong", request));
        verify(users, never()).save(any());
    }

    @Test
    void setupRejectsShortPassword() {
        AdminUserRepository users = mock(AdminUserRepository.class);
        when(users.count()).thenReturn(0L);
        AuthController controller = new AuthController(users, new BCryptPasswordEncoder(),
                mock(AuthenticationManager.class), "setup-secret");
        AuthController.SetupRequest request = new AuthController.SetupRequest();
        request.username = "manager";
        request.password = "short";

        assertThrows(ResponseStatusException.class, () -> controller.setup("setup-secret", request));
        verify(users, never()).save(any());
    }
}
