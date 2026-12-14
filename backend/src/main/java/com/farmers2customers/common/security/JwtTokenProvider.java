package com.farmers2customers.common.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jwt.SignedJWT;

/**
 * Issues and verifies RS256 access JWTs (SECURITY_ARCHITECTURE §1.3).
 * Claims: {@code sub} (user id), {@code userType}, {@code roles}, {@code jti},
 * {@code iat}, {@code exp}, {@code iss}, {@code aud}.
 *
 * Signing keys come from {@code f2c.security.jwt.private-key-pem} /
 * {@code public-key-pem} (PKCS#8 / X.509 PEM). When neither is configured —
 * local dev and tests — an ephemeral RSA-2048 keypair is generated at startup;
 * tokens then die with the process, which is the desired dev behaviour.
 */
@Component
public class JwtTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenProvider.class);
    private static final JWSAlgorithm ALG = JWSAlgorithm.RS256;

    private final SecurityProperties properties;
    private final RSAKey rsaKey;

    public JwtTokenProvider(SecurityProperties properties) {
        this(properties, null);
    }

    @Autowired
    public JwtTokenProvider(SecurityProperties properties, Environment env) {
        this.properties = properties;
        boolean devProfile = env != null && env.acceptsProfiles(Profiles.of("dev"));
        this.rsaKey = loadOrGenerateKey(devProfile);
    }

    public String issueAccessToken(Long userId, String userType, Set<String> roles) {
        return issueToken(userId, userType, roles, properties.getJwt().getAccessTokenTtl());
    }

    /** Short-lived token scoped strictly to MFA enrollment endpoints. */
    public String issueMfaBootstrapToken(Long userId) {
        return issueToken(userId, "MFA_BOOTSTRAP", Set.of("MFA_BOOTSTRAP"), Duration.ofMinutes(5));
    }

    private String issueToken(Long userId, String userType, Set<String> roles, Duration ttl) {
        SecurityProperties.Jwt jwt = properties.getJwt();
        Instant now = Instant.now();
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(String.valueOf(userId))
                    .issuer(jwt.getIssuer())
                    .audience(jwt.getAudience())
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plus(ttl)))
                    .jwtID(UUID.randomUUID().toString())
                    .claim("userType", userType)
                    .claim("roles", roles == null ? List.of() : List.copyOf(roles))
                    .build();
            SignedJWT signed = new SignedJWT(
                    new JWSHeader.Builder(ALG).keyID(jwt.getKeyId()).build(), claims);
            JWSSigner signer = new RSASSASigner(rsaKey);
            signed.sign(signer);
            return signed.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to sign access token", e);
        }
    }

    /**
     * Verifies signature, issuer, audience and expiry. Returns the claims on
     * success; throws {@link TokenValidationException} on any failure.
     */
    public JWTClaimsSet verify(String token) {
        try {
            if (token == null) {
                throw new TokenValidationException("Malformed token");
            }
            String[] parts = token.split("\\.", -1);
            if (parts.length != 3 || parts[2].isEmpty() || parts[2].length() % 4 == 1) {
                throw new TokenValidationException("Malformed token");
            }
            Base64.getUrlDecoder().decode(parts[2]);
            SignedJWT jwt = SignedJWT.parse(token);
            if (!ALG.equals(jwt.getHeader().getAlgorithm())) {
                throw new TokenValidationException("Unexpected token algorithm");
            }
            JWSVerifier verifier = new RSASSAVerifier(rsaKey.toRSAPublicKey());
            if (!jwt.verify(verifier)) {
                throw new TokenValidationException("Invalid token signature");
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            SecurityProperties.Jwt cfg = properties.getJwt();
            if (!cfg.getIssuer().equals(claims.getIssuer())) {
                throw new TokenValidationException("Invalid token issuer");
            }
            List<String> aud = claims.getAudience();
            if (aud == null || !aud.contains(cfg.getAudience())) {
                throw new TokenValidationException("Invalid token audience");
            }
            Date exp = claims.getExpirationTime();
            if (exp == null || !exp.toInstant().isAfter(Instant.now())) {
                throw new TokenValidationException("Token expired");
            }
            return claims;
        } catch (TokenValidationException e) {
            throw e;
        } catch (Exception e) {
            throw new TokenValidationException("Malformed token");
        }
    }

    private RSAKey loadOrGenerateKey(boolean persistDevKey) {
        SecurityProperties.Jwt jwt = properties.getJwt();
        String privPem = jwt.getPrivateKeyPem();
        String pubPem = jwt.getPublicKeyPem();
        try {
            if (privPem != null && !privPem.isBlank() && pubPem != null && !pubPem.isBlank()) {
                PrivateKey privateKey = parsePrivateKey(privPem);
                PublicKey publicKey = parsePublicKey(pubPem);
                return new RSAKey.Builder((RSAPublicKey) publicKey)
                        .privateKey((RSAPrivateKey) privateKey)
                        .keyID(jwt.getKeyId())
                        .build();
            }
        } catch (Exception e) {
            throw new IllegalStateException("Invalid JWT PEM keys in f2c.security.jwt", e);
        }
        if (persistDevKey) {
            RSAKey cached = loadOrPersistDevKey(jwt.getKeyId());
            if (cached != null) return cached;
        }
        try {
            log.warn("No JWT PEM keys configured — generating ephemeral RSA keypair (dev only)");
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(3072);
            KeyPair pair = gen.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                    .privateKey((RSAPrivateKey) pair.getPrivate())
                    .keyID(jwt.getKeyId())
                    .build();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate JWT keypair", e);
        }
    }

    private RSAKey loadOrPersistDevKey(String keyId) {
        Path keyFile = Path.of(System.getProperty("user.home"), ".f2c", "dev-jwt.properties");
        try {
            if (Files.exists(keyFile)) {
                Properties props = new Properties();
                try (var in = Files.newInputStream(keyFile)) {
                    props.load(in);
                }
                String priv = props.getProperty("privateKey");
                String pub = props.getProperty("publicKey");
                if (priv != null && !priv.isBlank() && pub != null && !pub.isBlank()) {
                    return new RSAKey.Builder((RSAPublicKey) parsePublicKey(pub))
                            .privateKey((RSAPrivateKey) parsePrivateKey(priv))
                            .keyID(keyId)
                            .build();
                }
            }
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(3072);
            KeyPair pair = gen.generateKeyPair();
            String privB64 = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
            String pubB64 = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
            Files.createDirectories(keyFile.getParent());
            Properties props = new Properties();
            props.setProperty("privateKey", privB64);
            props.setProperty("publicKey", pubB64);
            try (var out = Files.newOutputStream(keyFile)) {
                props.store(out, "F2C local dev RSA keypair (auto-generated, do not commit)");
            }
            log.info("Generated and persisted local dev JWT keypair at {}", keyFile);
            return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                    .privateKey((RSAPrivateKey) pair.getPrivate())
                    .keyID(keyId)
                    .build();
        } catch (IOException e) {
            log.warn("Could not persist dev JWT keypair at {}, falling back to ephemeral key", keyFile, e);
            return null;
        } catch (Exception e) {
            log.warn("Could not load persisted dev JWT keypair at {}, falling back to ephemeral key", keyFile, e);
            return null;
        }
    }

    private static PrivateKey parsePrivateKey(String pem) throws Exception {
        byte[] der = Base64.getDecoder().decode(stripPem(pem));
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    private static PublicKey parsePublicKey(String pem) throws Exception {
        byte[] der = Base64.getDecoder().decode(stripPem(pem));
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
    }

    private static String stripPem(String pem) {
        return pem.replaceAll("-----BEGIN [^-]+-----", "")
                .replaceAll("-----END [^-]+-----", "")
                .replaceAll("\\s", "");
    }

    /** Raised for any token that fails verification; maps to 401 TOKEN_INVALID. */
    public static class TokenValidationException extends RuntimeException {
        public TokenValidationException(String message) {
            super(message);
        }
    }
}
