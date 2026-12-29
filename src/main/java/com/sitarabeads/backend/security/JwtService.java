
package com.sitarabeads.backend.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

@Service
public class JwtService {

    @Value("${app.jwt.secret}")
    private String secret;

    @Value("${app.jwt.access-ttl}")
    private Duration accessTokenExpiration;

    @Value("${app.jwt.refresh-ttl}")
    private Duration refreshTokenExpiration;

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public String extractSessionId(String token) {
        return extractClaim(token, claims ->
                claims.get("sid", String.class));
    }

    public <T> T extractClaim(
            String token,
            Function<Claims, T> claimsResolver
    ) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    public String generateAccessToken(
            UserDetails userDetails,
            String sessionId
    ) {
        Map<String, Object> extraClaims = new HashMap<>();
        extraClaims.put("sid", sessionId);
        extraClaims.put("type", "access");

        return buildToken(
                extraClaims,
                userDetails.getUsername(),
                accessTokenExpiration.toMillis()
        );
    }

    public String generateRefreshToken(
            UserDetails userDetails,
            String sessionId
    ) {
        Map<String, Object> extraClaims = new HashMap<>();
        extraClaims.put("sid", sessionId);
        extraClaims.put("type", "refresh");

        return buildToken(
                extraClaims,
                userDetails.getUsername(),
                refreshTokenExpiration.toMillis()
        );
    }

    public String generateSessionId() {
        return UUID.randomUUID().toString();
    }

    public long getAccessTokenExpirationSeconds() {
        return accessTokenExpiration.toSeconds();
    }

    public long getRefreshTokenExpirationMs() {
        return refreshTokenExpiration.toMillis();
    }

    public boolean isTokenValid(
            String token,
            UserDetails userDetails
    ) {
        final String username = extractUsername(token);

        return username.equals(userDetails.getUsername())
                && !isTokenExpired(token);
    }

    public boolean isRefreshToken(String token) {
        String type = extractClaim(
                token,
                claims -> claims.get("type", String.class)
        );

        return "refresh".equals(type);
    }

    public boolean isAccessToken(String token) {
        String type = extractClaim(
                token,
                claims -> claims.get("type", String.class)
        );

        return "access".equals(type);
    }

    private String buildToken(
            Map<String, Object> extraClaims,
            String subject,
            long expirationMs
    ) {
        long now = System.currentTimeMillis();

        return Jwts.builder()
                .claims(extraClaims)
                .subject(subject)
                .issuedAt(new Date(now))
                .expiration(new Date(now + expirationMs))
                .signWith(getSignInKey())
                .compact();
    }

    private boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    private Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSignInKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey getSignInKey() {
        byte[] keyBytes;

        try {
            keyBytes = Decoders.BASE64.decode(secret);
        } catch (Exception e) {
            keyBytes = secret.getBytes();
        }

        return Keys.hmacShaKeyFor(
                keyBytes.length >= 32
                        ? keyBytes
                        : secret.getBytes()
        );
    }
}
