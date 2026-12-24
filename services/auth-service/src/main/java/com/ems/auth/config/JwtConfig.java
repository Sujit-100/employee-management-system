package com.ems.auth.config;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

// The private key signs tokens and never leaves this service. The public key
// can only check them, so every other service is allowed to have it.
@Configuration
public class JwtConfig {

    @Bean
    public RSAKey signingKey(
            @Value("${auth.jwt.private-key}") String encodedKey)
            throws GeneralSecurityException, JOSEException {

        KeyFactory keyFactory = KeyFactory.getInstance("RSA");

        RSAPrivateCrtKey privateKey = (RSAPrivateCrtKey)
                keyFactory.generatePrivate(new PKCS8EncodedKeySpec(
                        Base64.getDecoder().decode(encodedKey.trim())));

        if (privateKey.getModulus().bitLength() < 2048) {
            throw new IllegalStateException(
                    "JWT_PRIVATE_KEY must have at least 2048 bits");
        }

        RSAPublicKey publicKey = (RSAPublicKey) keyFactory.generatePublic(
                new RSAPublicKeySpec(
                        privateKey.getModulus(),
                        privateKey.getPublicExponent()));

        return new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .keyIDFromThumbprint()
                .build();
    }

    @Bean
    public JwtEncoder jwtEncoder(RSAKey signingKey) {
        return new NimbusJwtEncoder(
                new ImmutableJWKSet<>(new JWKSet(signingKey)));
    }

    // Checks signature, expiration and issuer
    @Bean
    public JwtDecoder jwtDecoder(
            RSAKey signingKey,
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}")
            String issuer) throws JOSEException {

        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withPublicKey(signingKey.toRSAPublicKey())
                .build();
        decoder.setJwtValidator(
                JwtValidators.createDefaultWithIssuer(issuer));

        return decoder;
    }
}
