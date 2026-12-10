package com.jamesrios.crm.service;

import com.jamesrios.crm.config.JwtConfig;
import com.jamesrios.crm.dto.request.LoginRequestDTO;
import com.jamesrios.crm.dto.response.*;
import com.jamesrios.crm.entity.Rol.Codigo;
import com.jamesrios.crm.entity.Usuario;
import com.jamesrios.crm.exception.IdentidadNoDisponibleException;
import com.jamesrios.crm.repository.UsuarioRepository;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.CannotCreateTransactionException;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class AuthService {
    private final UsuarioRepository usuarios;
    private final BCryptPasswordEncoder claves;
    private final JwtEncoder tokens;
    private final Duration vigencia;
    private final String hashAlternativo;

    public AuthService(
            UsuarioRepository usuarios,
            BCryptPasswordEncoder claves,
            JwtEncoder tokens,
            Duration vigencia) {
        this.usuarios = usuarios;
        this.claves = claves;
        this.tokens = tokens;
        this.vigencia = vigencia;
        this.hashAlternativo = claves.encode(UUID.randomUUID().toString());
    }

    public SesionResponseDTO ingresar(LoginRequestDTO dto) {
        var usuario = usuarios.findByNombreUsuario(dto.usuario().toLowerCase(Locale.ROOT));
        boolean coincide =
                claves.matches(
                        dto.clave(), usuario.map(Usuario::getClaveHash).orElse(hashAlternativo));
        if (!coincide || usuario.isEmpty() || !usuario.get().isActivo()) {
            throw new BadCredentialsException("Credenciales inválidas.");
        }
        var u = usuario.get();
        var cuenta =
                new UsuarioResponseDTO(u.getId(), u.getNombreUsuario(), u.getRol().getCodigo());
        Instant ahora = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant fin = ahora.plus(vigencia);
        var claims =
                JwtClaimsSet.builder()
                        .issuer(JwtConfig.EMISOR)
                        .subject(cuenta.usuario())
                        .id(UUID.randomUUID().toString())
                        .issuedAt(ahora)
                        .expiresAt(fin)
                        .claim("uid", cuenta.id())
                        .claim("rol", cuenta.rol().name())
                        .build();
        var cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
        var jwt = tokens.encode(JwtEncoderParameters.from(cabecera, claims));
        return new SesionResponseDTO(jwt.getTokenValue(), fin, cuenta);
    }

    public UsuarioResponseDTO cuenta(Jwt jwt) {
        try {
            long id = Long.parseLong(jwt.getClaimAsString("uid"));
            return new UsuarioResponseDTO(
                    id, jwt.getSubject(), Codigo.valueOf(jwt.getClaimAsString("rol")));
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new InvalidBearerTokenException("Cuenta inválida.");
        }
    }

    public JwtAuthenticationToken autenticar(Jwt jwt) {
        var cuenta = cuenta(jwt);
        try {
            if (usuarios.cuentasVigentes(cuenta.usuario(), cuenta.id(), cuenta.rol()) != 1) {
                throw new InvalidBearerTokenException("La sesión dejó de ser válida.");
            }
        } catch (DataAccessResourceFailureException | CannotCreateTransactionException ex) {
            throw new IdentidadNoDisponibleException(ex);
        }
        var permiso = new SimpleGrantedAuthority("ROLE_" + cuenta.rol().name());
        return new JwtAuthenticationToken(jwt, List.of(permiso));
    }
}
