package com.smartgym.controller;

import com.smartgym.model.AdminUser;
import com.smartgym.repository.AdminUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AdminUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final String setupToken;

    public AuthController(AdminUserRepository users, PasswordEncoder passwordEncoder,
                          AuthenticationManager authenticationManager,
                          @Value("${smartgym.setup-token:}") String setupToken) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.setupToken = setupToken;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of("setupRequired", users.count() == 0,
                "setupAvailable", setupToken != null && !setupToken.isBlank());
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/setup")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> setup(@RequestHeader(value = "X-Setup-Token", required = false) String suppliedToken,
                                     @RequestBody SetupRequest request) {
        if (setupToken == null || setupToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "First-admin setup is not enabled");
        }
        if (!secureEquals(setupToken, suppliedToken)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid setup token");
        }
        if (users.count() != 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An administrator already exists");
        }
        if (request.username == null || !request.username.matches("[A-Za-z0-9._-]{3,64}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Username must be 3-64 letters, numbers, dots, underscores or hyphens");
        }
        if (request.password == null || request.password.length() < 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 12 characters");
        }

        AdminUser admin = new AdminUser();
        admin.username = request.username.trim();
        admin.passwordHash = passwordEncoder.encode(request.password);
        admin.createdAt = LocalDateTime.now();
        users.save(admin);
        return Map.of("username", admin.username, "created", true);
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest request,
                                     HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.username, request.password));
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            new HttpSessionSecurityContextRepository().saveContext(context, httpRequest, httpResponse);
            httpRequest.getSession(true).setMaxInactiveInterval(30 * 60);
            return Map.of("username", authentication.getName(), "role",
                    authentication.getAuthorities().iterator().next().getAuthority());
        } catch (AuthenticationException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
    }

    @GetMapping("/me")
    public Map<String, Object> me(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        return Map.of("username", authentication.getName(), "role",
                authentication.getAuthorities().iterator().next().getAuthority());
    }

    private boolean secureEquals(String expected, String supplied) {
        if (supplied == null) return false;
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }

    public static class LoginRequest {
        public String username;
        public String password;
    }

    public static class SetupRequest {
        public String username;
        public String password;
    }
}
