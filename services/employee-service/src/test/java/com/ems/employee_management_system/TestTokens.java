package com.ems.employee_management_system;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;

// Plays auth-service: offers a public key and signs tokens with its own key,
// which is new in every test run
public final class TestTokens {

    private static final String ISSUER = "ems-auth-service";

    private static final RSAKey KEY = newKey();

    private TestTokens() {
    }

    // Value for spring.security.oauth2.resourceserver.jwt.jwk-set-uri
    public static String startKeyServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(
                    InetAddress.getLoopbackAddress(), 0), 0);
            byte[] keys = new JWKSet(KEY.toPublicJWK()).toString()
                    .getBytes(StandardCharsets.UTF_8);
            server.createContext("/jwks", exchange -> {
                exchange.getResponseHeaders()
                        .add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, keys.length);
                exchange.getResponseBody().write(keys);
                exchange.close();
            });
            server.start();
            return "http://localhost:" + server.getAddress().getPort() + "/jwks";
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static String valid(String role, Long employeeId) {
        return sign(KEY, ISSUER, role, employeeId, 600);
    }

    // Two minutes ago, because one minute of clock difference is tolerated
    public static String expired(String role) {
        return sign(KEY, ISSUER, role, null, -120);
    }

    // Claims the right key ID but is signed with another key
    public static String forged(String role) {
        return sign(newKey(), ISSUER, role, null, 600);
    }

    public static String wrongIssuer(String role) {
        return sign(KEY, "somebody-else", role, null, 600);
    }

    private static String sign(RSAKey key, String issuer, String role,
                               Long employeeId, long secondsLeft) {
        try {
            Instant expiresAt = Instant.now().plusSeconds(secondsLeft);
            SignedJWT token = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256)
                            .keyID("test").build(),
                    new JWTClaimsSet.Builder()
                            .issuer(issuer)
                            .subject("1")
                            .issueTime(Date.from(expiresAt.minusSeconds(1800)))
                            .expirationTime(Date.from(expiresAt))
                            .claim("roles", List.of(role))
                            .claim("employee_id", employeeId)
                            .build());
            token.sign(new RSASSASigner(key));
            return token.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("test").generate();
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
