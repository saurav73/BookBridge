package com.bookbridge.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.stereotype.Component;

/**
 * Salted SHA-256 password hashing wrapper used by the auth flow (not BCrypt:
 * a random 16-byte salt is prepended to the digest and the pair is Base64-encoded).
 */
@Component
public class PasswordEncoder {
    
    private static final int SALT_LENGTH = 16;
    private static final String ALGORITHM = "SHA-256";
    
    /**
     * Hashes a raw password with a random salt and returns the combined result.
     *
     * @param password the raw password
     * @return the Base64-encoded salted hash
     * @throws IllegalArgumentException if the password is null
     */
    public String encode(String password) {
        // Reject up front instead of NPE-ing on getBytes() below; callers
        // already validate non-blank passwords, so this only fires on a
        // programming error and should say so clearly.
        if (password == null) {
            throw new IllegalArgumentException("Password must not be null");
        }
        try {
            // Generate a random salt
            SecureRandom random = new SecureRandom();
            byte[] salt = new byte[SALT_LENGTH];
            random.nextBytes(salt);
            
            // Hash the password with the salt
            MessageDigest md = MessageDigest.getInstance(ALGORITHM);
            md.update(salt);
            byte[] hashedPassword = md.digest(password.getBytes(StandardCharsets.UTF_8));
            
            // Combine salt and hashed password
            byte[] combined = new byte[salt.length + hashedPassword.length];
            System.arraycopy(salt, 0, combined, 0, salt.length);
            System.arraycopy(hashedPassword, 0, combined, salt.length, hashedPassword.length);
            
            // Encode as Base64 string
            return Base64.getEncoder().encodeToString(combined);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("Error encoding password", e);
        }
    }
    
    /**
     * Verifies a raw password against the stored salted hash.
     *
     * @param rawPassword the raw password to check
     * @param encodedPassword the stored Base64-encoded hash
     * @return true when the password matches
     */
    public boolean matches(String rawPassword, String encodedPassword) {
        // A missing raw or stored password can never match (for example a
        // legacy account row with no stored hash); say so directly instead
        // of relying on the catch-all below swallowing the NPE.
        if (rawPassword == null || encodedPassword == null) {
            return false;
        }
        try {
            // Decode the stored password
            byte[] combined = Base64.getDecoder().decode(encodedPassword);
            
            // Extract the salt
            byte[] salt = new byte[SALT_LENGTH];
            System.arraycopy(combined, 0, salt, 0, SALT_LENGTH);
            
            // Hash the raw password with the extracted salt
            MessageDigest md = MessageDigest.getInstance(ALGORITHM);
            md.update(salt);
            byte[] hashedPassword = md.digest(rawPassword.getBytes(StandardCharsets.UTF_8));
            
            // Compare the hashed passwords
            byte[] storedHash = new byte[combined.length - SALT_LENGTH];
            System.arraycopy(combined, SALT_LENGTH, storedHash, 0, storedHash.length);
            
            // Constant-time comparison: an early-exit byte loop leaks how
            // many leading bytes matched through response timing.
            return MessageDigest.isEqual(storedHash, hashedPassword);
        } catch (Exception e) {
            return false;
        }
    }
}
