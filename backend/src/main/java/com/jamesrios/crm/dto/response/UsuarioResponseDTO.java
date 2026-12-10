package com.jamesrios.crm.dto.response;

import com.jamesrios.crm.entity.Rol.Codigo;

public record UsuarioResponseDTO(long id, String usuario, Codigo rol) {}
