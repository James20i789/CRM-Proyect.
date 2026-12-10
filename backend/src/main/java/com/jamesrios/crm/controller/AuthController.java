package com.jamesrios.crm.controller;

import com.jamesrios.crm.dto.request.LoginRequestDTO;
import com.jamesrios.crm.dto.response.*;
import com.jamesrios.crm.service.AuthService;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    public SesionResponseDTO login(@Valid @RequestBody LoginRequestDTO dto) {
        return auth.ingresar(dto);
    }

    @GetMapping("/me")
    public UsuarioResponseDTO me(@AuthenticationPrincipal Jwt jwt) {
        return auth.cuenta(jwt);
    }
}
