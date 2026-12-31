package com.isport.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.http.ResponseEntity;
import com.isport.community.SignupService;
import org.springframework.web.bind.annotation.RestController;

import com.isport.dto.LoginRequest;
import com.isport.dto.LoginResponse;
import com.isport.dto.RegisterRequest;

import com.isport.service.AuthService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    private final SignupService signup;

    public AuthController(AuthService authService, SignupService signup) {
        this.signup = signup;
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {
        if (signup.requiresVerification()) return ResponseEntity.accepted().body(signup.begin(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/register/confirm")
    public ResponseEntity<?> confirm(@RequestBody SignupService.LinkProof proof) {
        return ResponseEntity.status(HttpStatus.CREATED).body(signup.confirm(proof));
    }

    @PostMapping("/register/verify")
    public ResponseEntity<?> verify(@RequestBody SignupService.Confirmation request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(signup.finish(request));
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }
}
