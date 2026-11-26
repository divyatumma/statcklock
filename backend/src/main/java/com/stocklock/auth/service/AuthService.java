package com.stocklock.auth.service;

import com.stocklock.auth.dto.AuthResponse;
import com.stocklock.auth.dto.LoginRequest;
import com.stocklock.auth.dto.RegisterRequest;
import com.stocklock.auth.entity.User;
import com.stocklock.auth.repository.UserRepository;
import com.stocklock.auth.security.AuthenticatedUser;
import com.stocklock.auth.security.JwtService;
import com.stocklock.common.exception.ResourceConflictException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final long expirationMs;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, JwtService jwtService,
                       @Value("${stocklock.jwt.expiration-ms}") long expirationMs) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.expirationMs = expirationMs;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(java.util.Locale.ROOT);
        if (userRepository.existsByUsername(username)) {
            throw new ResourceConflictException("Username is already in use");
        }
        if (userRepository.existsByEmail(email)) {
            throw new ResourceConflictException("Email is already in use");
        }

        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole("USER");
        user.setEnabled(true);
        user = userRepository.saveAndFlush(user);
        return createResponse(AuthenticatedUser.from(user));
    }

    public AuthResponse login(LoginRequest request) {
        var authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));
        return createResponse((AuthenticatedUser) authentication.getPrincipal());
    }

    private AuthResponse createResponse(AuthenticatedUser user) {
        return new AuthResponse(jwtService.generateToken(user), "Bearer", expirationMs,
                user.username(), user.role());
    }
}
