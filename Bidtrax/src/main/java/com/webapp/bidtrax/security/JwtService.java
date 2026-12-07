package com.webapp.bidtrax.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationMs;
    private final Clock clock;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-ms}") long expirationMs,
            Clock clock
    ) {
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
        this.clock = clock;
    }

    public String generateToken(UserPrincipal userPrincipal) {
        Instant now=Instant.now(clock);
        return Jwts.builder()
                .subject(userPrincipal.getEmail())
                .claim("userId",userPrincipal.getId())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(expirationMs)))
                .signWith(signingKey)
                .compact();
    }

    public String extractEmail(String token)
    {
        return parseClaims(token).getSubject();
    }

    public boolean isTokenValid(String token, UserPrincipal userPrincipal) {
        Claims claims=parseClaims(token);
        String email=claims.getSubject();
        Date expiration=claims.getExpiration();
        return email.equals(userPrincipal.getEmail()) && expiration.after(Date.from(Instant.now(clock)));
    }

    private Claims parseClaims(String token)
    {
        return Jwts.parser()
                .verifyWith(signingKey)
                .clock(()->Date.from(Instant.now(clock)))
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
