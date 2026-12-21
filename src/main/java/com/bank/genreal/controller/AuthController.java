package com.bank.genreal.controller;

import com.bank.genreal.dto.Auth.*;
import com.bank.genreal.service.AuthService;
import com.bank.genreal.service.SessionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Exposes registration, authentication, and session operations. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService auth;
    private final SessionService sessions;

    /** Returns the authenticated customer's current profile. */
    @GetMapping("/customers/me")
    public Profile profile() {
        return auth.profile();
    }

    /** Validates a registration request and creates a customer. */
    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Profile register(@Valid @RequestBody Registration request) {
        return auth.register(request);
    }

    /** Authenticates credentials and returns access and refresh tokens. */
    @PostMapping("/auth/login")
    public Tokens login(@Valid @RequestBody Login request) {
        return auth.login(request);
    }

    /** Rotates a refresh token and returns a new token pair. */
    @PostMapping("/auth/refresh")
    public Tokens refresh(@RequestBody Refresh request) {
        return sessions.rotate(request.refreshToken());
    }

    /** Revokes the refresh-token family supplied by the caller. */
    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@RequestBody Refresh request) {
        sessions.logout(request.refreshToken());
    }
}
