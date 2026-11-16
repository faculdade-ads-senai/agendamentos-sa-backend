package com.agendaSa.auth.dto;

import com.agendaSa.usuarios.dto.UsuarioResponse;

public record LoginResponse(String accessToken, String tokenType, long expiresIn, UsuarioResponse usuario) {}
