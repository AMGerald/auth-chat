package com.chatapp.auth.auth;

import com.chatapp.auth.auth.dto.AuthResponse;
import com.chatapp.auth.auth.dto.LoginRequest;
import com.chatapp.auth.auth.dto.RegisterRequest;
import com.chatapp.auth.security.JwtService;
import com.chatapp.auth.user.User;
import com.chatapp.auth.user.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final JwtService jwtService;

    @PostMapping("/register")
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        User user = userService.register(request.name(), request.email(), request.password());
        return new AuthResponse(jwtService.generateToken(user.getId(), user.getName()));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        User user = userService.validateCredentials(request.email(), request.password());
        return new AuthResponse(jwtService.generateToken(user.getId(), user.getName()));
    }
}
