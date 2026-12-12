package com.bookbridge.util;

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
     */
    public String encode(String password) {
        try {
            // Generate a random salt
            SecureRandom random = new SecureRandom();
            byte[] salt = new byte[SALT_LENGTH];
            random.nextBytes(salt);
            
            // Hash the password with the salt
            MessageDigest md = MessageDigest.getInstance(ALGORITHM);
            md.update(salt);
            byte[] hashedPassword = md.digest(password.getBytes());
            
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
        try {
            // Decode the stored password
            byte[] combined = Base64.getDecoder().decode(encodedPassword);
            
            // Extract the salt
            byte[] salt = new byte[SALT_LENGTH];
            System.arraycopy(combined, 0, salt, 0, SALT_LENGTH);
            
            // Hash the raw password with the extracted salt
            MessageDigest md = MessageDigest.getInstance(ALGORITHM);
            md.update(salt);
            byte[] hashedPassword = md.digest(rawPassword.getBytes());
            
            // Compare the hashed passwords
            byte[] storedHash = new byte[combined.length - SALT_LENGTH];
            System.arraycopy(combined, SALT_LENGTH, storedHash, 0, storedHash.length);
            
            // Compare the hashes
            if (storedHash.length != hashedPassword.length) {
                return false;
            }
            
            for (int i = 0; i < storedHash.length; i++) {
                if (storedHash[i] != hashedPassword[i]) {
                    return false;
                }
            }
            
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
