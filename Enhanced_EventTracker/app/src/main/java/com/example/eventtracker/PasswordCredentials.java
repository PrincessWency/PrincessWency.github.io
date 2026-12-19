package com.example.eventtracker;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Records a per-account salt and KDF parameters, so existing hashes remain verifiable. */
final class PasswordCredentials {
    static final String SHA256 = "PBKDF2WithHmacSHA256";
    static final String SHA1 = "PBKDF2WithHmacSHA1";
    private static final SecureRandom RANDOM = new SecureRandom();

    final String algorithm;
    final int iterations;
    final byte[] salt;
    final byte[] hash;

    PasswordCredentials(String algorithm, int iterations, byte[] salt, byte[] hash) {
        this.algorithm = algorithm;
        this.iterations = iterations;
        this.salt = salt;
        this.hash = hash;
    }

    static PasswordCredentials create(char[] password, boolean hasSha256) {
        String algorithm = hasSha256 ? SHA256 : SHA1;
        int iterations = hasSha256 ? 600_000 : 1_300_000;
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return new PasswordCredentials(algorithm, iterations, salt,
                derive(password, algorithm, iterations, salt));
    }

    boolean matches(char[] password) {
        return MessageDigest.isEqual(hash, derive(password, algorithm, iterations, salt));
    }

    private static byte[] derive(char[] password, String algorithm, int iterations, byte[] salt) {
        PBEKeySpec specification = new PBEKeySpec(password, salt, iterations, 256);
        try {
            return SecretKeyFactory.getInstance(algorithm).generateSecret(specification).getEncoded();
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Password storage is unavailable.", failure);
        } finally {
            specification.clearPassword();
        }
    }
}
