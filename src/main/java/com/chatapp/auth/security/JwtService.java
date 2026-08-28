package com.chatapp.auth.security;

import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * Firma JWT HS256 con el mismo JWT_SECRET/JWT_ALGORITHM que valida `chat` localmente.
 * El secreto debe tener al menos 32 caracteres: la librería jjwt exige >=256 bits para HS256
 * (a diferencia de `jsonwebtoken` en Node, que no lo valida).
 */
@Service
public class JwtService {

    private final SecretKey key;

    public JwtService(@Value("${jwt.secret}") String secret) {
        this.key = io.jsonwebtoken.security.Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateToken(Long id, String name) {
        return Jwts.builder()
            .claim("id", id)
            .claim("name", name)
            .signWith(key, Jwts.SIG.HS256)
            .compact();
    }
}
