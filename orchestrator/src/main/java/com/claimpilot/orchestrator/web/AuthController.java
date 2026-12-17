package com.claimpilot.orchestrator.web;

import com.claimpilot.orchestrator.domain.UserAccount;
import com.claimpilot.orchestrator.dto.Dtos.*;
import com.claimpilot.orchestrator.repo.UserRepository;
import com.claimpilot.orchestrator.security.JwtService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthController(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest r) {
        UserAccount u = users.findByUsername(r.username())
                .filter(x -> encoder.matches(r.password(), x.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password"));
        return new AuthResponse(jwt.issue(u.getUsername(), u.getRole()), u.getUsername(), u.getRole());
    }

    /** Self-service sign-up always creates a CLAIMANT; staff accounts are never creatable through the API. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest r) {
        if (users.findByUsername(r.username()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already taken");
        }
        UserAccount u = users.save(new UserAccount(r.username(), encoder.encode(r.password()), "CLAIMANT"));
        return new AuthResponse(jwt.issue(u.getUsername(), u.getRole()), u.getUsername(), u.getRole());
    }
}
