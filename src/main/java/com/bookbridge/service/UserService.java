package com.bookbridge.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import javax.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.bookbridge.exception.ResourceNotFoundException;
import com.bookbridge.exception.UserAlreadyExistsException;
import com.bookbridge.model.User;
import com.bookbridge.model.UserRole;
import com.bookbridge.repository.UserRepository;
import com.bookbridge.util.FileStorageService;
import com.bookbridge.util.PasswordEncoder;

@Service
/**
 * Business logic for user registration, authentication, and session handling.
 */
public class UserService {
    
    private static final String USER_SESSION_KEY = "currentUser";
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private PasswordEncoder passwordEncoder;
    
    @Autowired
    private FileStorageService fileStorageService;
    
    /**
     * Registers a new user: checks uniqueness, hashes the password, stores optional
     * ID and PAN documents, and assigns the default USER role.
     *
     * @param user the user to register
     * @param idCardImage optional ID card image, may be null or empty
     * @param panDocumentImage optional PAN document image, may be null or empty
     * @return the saved user
     * @throws UserAlreadyExistsException if the username or email is taken
     * @throws IllegalArgumentException if the username, email, password or
     *         full name is null or blank
     */
    @Transactional
    public User registerUser(User user, MultipartFile idCardImage, MultipartFile panDocumentImage) {
        if (user == null || isBlank(user.getUsername()) || isBlank(user.getEmail())
                || isBlank(user.getPassword()) || isBlank(user.getFullName())) {
            throw new IllegalArgumentException(
                    "Username, email, password and full name must not be blank");
        }
        // Trim identity fields so the duplicate checks below compare the
        // values that are actually stored (' alice ' vs 'alice'). Email
        // is also lower-cased: mailbox names are case-insensitive, so
        // 'Alice@Example.com' and 'alice@example.com' are one account,
        // not two, whatever collation the database happens to use.
        user.setUsername(user.getUsername().trim());
        user.setEmail(user.getEmail().trim().toLowerCase(Locale.ROOT));
        user.setFullName(user.getFullName().trim());

        if (userRepository.existsByUsername(user.getUsername())) {
            throw new UserAlreadyExistsException("Username already exists");
        }
        
        if (userRepository.existsByEmail(user.getEmail())) {
            throw new UserAlreadyExistsException("Email already exists");
        }
        
        // Hash the password
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        
        // Set default role
        user.setRole(UserRole.USER);
        
        // Set creation time
        user.setCreatedAt(LocalDateTime.now());

        // Clear server-owned fields a caller may have preset: a preset
        // id makes save() merge over that existing account instead of
        // inserting a new one, preset document paths would point the
        // new account at files it never uploaded (later deleted as if
        // its own), and a new account has never logged in. Uploads
        // below set the document paths when files are actually given.
        user.setId(null);
        user.setIdCardImagePath(null);
        user.setPanDocumentImagePath(null);
        user.setLastLogin(null);
        
        // Store ID card image if provided
        if (idCardImage != null && !idCardImage.isEmpty()) {
            String idCardPath = fileStorageService.storeFile(idCardImage, "id_cards");
            user.setIdCardImagePath(idCardPath);
        }
        
        // Store PAN document image if provided
        if (panDocumentImage != null && !panDocumentImage.isEmpty()) {
            String panDocPath = fileStorageService.storeFile(panDocumentImage, "pan_documents");
            user.setPanDocumentImagePath(panDocPath);
        }
        
        return userRepository.save(user);
    }
    
    /**
     * Authenticates a user by credentials, updates last login, and stores the user
     * id in the session on success.
     *
     * @param username the login username
     * @param password the raw password to verify
     * @param session the HTTP session to populate on success
     * @return the authenticated user, or null when credentials are invalid
     */
    public User authenticateUser(String username, String password, HttpSession session) {
        // Registration and profile update store the username trimmed, so
        // trim here too: logging in as ' alice ' otherwise never matched
        // the stored 'alice' and failed with invalid credentials. The
        // password is not trimmed. Blank input is simply invalid
        // credentials (null -> 401), not a repository lookup.
        if (isBlank(username) || password == null || session == null) {
            return null;
        }
        Optional<User> userOpt = userRepository.findByUsername(username.trim());
        
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            
            if (passwordEncoder.matches(password, user.getPassword())) {
                // Update last login time
                user.setLastLogin(LocalDateTime.now());
                userRepository.save(user);
                
                // Store user in session
                session.setAttribute(USER_SESSION_KEY, user.getId());
                
                return user;
            }
        }
        
        return null;
    }
    
    /**
     * Clears the current user from the session and invalidates it.
     * A null session is a no-op (nobody is logged in).
     *
     * @param session the HTTP session to invalidate, may be null
     */
    public void logout(HttpSession session) {
        // No session means nobody is logged in; logging out is then a
        // no-op, not a NullPointerException. authenticateUser already
        // treats a null session this way.
        if (session == null) {
            return;
        }
        session.removeAttribute(USER_SESSION_KEY);
        session.invalidate();
    }
    
    /**
     * Resolves the logged-in user from the session.
     *
     * @param session the HTTP session holding the user id, may be null
     * @return the current user, or null when nobody is logged in
     */
    public User getCurrentUser(HttpSession session) {
        if (session == null) {
            return null;
        }
        // The attribute is normally the Long id stored at login, but a
        // stale or foreign session value of another type must read as
        // logged out, not throw ClassCastException on every endpoint
        // that resolves the current user.
        Object userId = session.getAttribute(USER_SESSION_KEY);

        if (userId instanceof Long) {
            return userRepository.findById((Long) userId)
                    .orElse(null);
        }

        return null;
    }
    
    /**
     * Reports whether the session holds a logged-in user.
     *
     * @param session the HTTP session to check, may be null
     * @return true when a user is logged in
     */
    public boolean isAuthenticated(HttpSession session) {
        // Match getCurrentUser: only a Long user id counts as logged in.
        return session != null
                && session.getAttribute(USER_SESSION_KEY) instanceof Long;
    }
    
    /**
     * Reports whether the session's logged-in user has the ADMIN role.
     *
     * @param session the HTTP session to check, may be null
     * @return true when the current user is an admin
     */
    public boolean isAdmin(HttpSession session) {
        User currentUser = getCurrentUser(session);
        return currentUser != null && UserRole.ADMIN.equals(currentUser.getRole());
    }
    
    /**
     * Finds a user by id, throwing when it does not exist.
     *
     * @param id the user id
     * @return the matching user
     * @throws ResourceNotFoundException if no user has the given id
     */
    public User getUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }
    
    /**
     * Finds a user by username, throwing when it does not exist.
     *
     * @param username the username
     * @return the matching user
     * @throws ResourceNotFoundException if no user has the given username
     * @throws IllegalArgumentException if the username is null or blank
     */
    public User getUserByUsername(String username) {
        // Registration, profile update and login all trim the username,
        // so trim here too: looking up ' alice ' otherwise never matched
        // the stored 'alice' and reported a registered user as missing.
        // Blank input is a caller error, not a repository lookup.
        if (isBlank(username)) {
            throw new IllegalArgumentException("Username must not be blank");
        }
        String normalizedUsername = username.trim();
        return userRepository.findByUsername(normalizedUsername)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found with username: " + normalizedUsername));
    }
    
    /**
     * Returns every registered user.
     *
     * @return all users
     */
    public List<User> getAllUsers() {
        return userRepository.findAll();
    }
    
    /**
     * Updates a user's profile fields, password, and documents, replacing stored
     * images only when new files are provided.
     *
     * @param id the user id
     * @param userDetails the new field values
     * @param idCardImage optional replacement ID card image, may be null or empty
     * @param panDocumentImage optional replacement PAN document image, may be null or empty
     * @return the updated user
     * @throws UserAlreadyExistsException if a changed username or email is taken
     * @throws IllegalArgumentException if a provided username, email, full
     *         name or password is blank (null means leave unchanged)
     */
    @Transactional
    public User updateUser(Long id, User userDetails, MultipartFile idCardImage, MultipartFile panDocumentImage) {
        if (userDetails == null
                || (userDetails.getUsername() != null && isBlank(userDetails.getUsername()))
                || (userDetails.getEmail() != null && isBlank(userDetails.getEmail()))
                || (userDetails.getFullName() != null && isBlank(userDetails.getFullName()))
                || (userDetails.getPassword() != null && !userDetails.getPassword().isEmpty()
                        && isBlank(userDetails.getPassword()))) {
            throw new IllegalArgumentException(
                    "Username, email, full name and password must not be blank when provided");
        }
        if (userDetails.getUsername() != null) {
            userDetails.setUsername(userDetails.getUsername().trim());
        }
        if (userDetails.getEmail() != null) {
            // Same normalization as registration (trim + lower case).
            userDetails.setEmail(userDetails.getEmail().trim().toLowerCase(Locale.ROOT));
        }
        if (userDetails.getFullName() != null) {
            userDetails.setFullName(userDetails.getFullName().trim());
        }

        User user = getUserById(id);
        
        if (userDetails.getUsername() != null && !userDetails.getUsername().equals(user.getUsername())) {
            if (userRepository.existsByUsername(userDetails.getUsername())) {
                throw new UserAlreadyExistsException("Username already exists");
            }
            user.setUsername(userDetails.getUsername());
        }
        
        if (userDetails.getEmail() != null && !userDetails.getEmail().equals(user.getEmail())) {
            // A case-only change of the user's own stored email (a row
            // saved before lower-casing) is not a duplicate of itself,
            // so only run the exists check for a genuinely new address.
            if (!userDetails.getEmail().equalsIgnoreCase(user.getEmail())
                    && userRepository.existsByEmail(userDetails.getEmail())) {
                throw new UserAlreadyExistsException("Email already exists");
            }
            user.setEmail(userDetails.getEmail());
        }
        
        if (userDetails.getFullName() != null) {
            user.setFullName(userDetails.getFullName());
        }
        
        // Update password if provided
        if (userDetails.getPassword() != null && !userDetails.getPassword().isEmpty()) {
            user.setPassword(passwordEncoder.encode(userDetails.getPassword()));
        }
        
        // Update ID card image if provided
        if (idCardImage != null && !idCardImage.isEmpty()) {
            // Delete old image if exists
            if (user.getIdCardImagePath() != null) {
                fileStorageService.deleteFile(user.getIdCardImagePath());
            }
            
            String idCardPath = fileStorageService.storeFile(idCardImage, "id_cards");
            user.setIdCardImagePath(idCardPath);
        }
        
        // Update PAN document image if provided
        if (panDocumentImage != null && !panDocumentImage.isEmpty()) {
            // Delete old image if exists
            if (user.getPanDocumentImagePath() != null) {
                fileStorageService.deleteFile(user.getPanDocumentImagePath());
            }
            
            String panDocPath = fileStorageService.storeFile(panDocumentImage, "pan_documents");
            user.setPanDocumentImagePath(panDocPath);
        }
        
        return userRepository.save(user);
    }
    
    /**
     * Deletes a user along with any stored ID and PAN document images.
     *
     * @param id the user id
     */
    @Transactional
    public void deleteUser(Long id) {
        User user = getUserById(id);
        
        // Delete user images if they exist
        if (user.getIdCardImagePath() != null) {
            fileStorageService.deleteFile(user.getIdCardImagePath());
        }
        
        if (user.getPanDocumentImagePath() != null) {
            fileStorageService.deleteFile(user.getPanDocumentImagePath());
        }
        
        userRepository.delete(user);
    }
    
    /**
     * Assigns a role to a user.
     *
     * @param id the user id
     * @param role the role to assign
     * @return the updated user
     * @throws IllegalArgumentException if the role is null
     */
    @Transactional
    public User setUserRole(Long id, UserRole role) {
        // The role column has no NOT NULL constraint, so a null here was
        // persisted and the account then matched neither USER nor ADMIN
        // (isAdmin false, role null in API responses) instead of the
        // request being rejected; the controller maps this to 400.
        if (role == null) {
            throw new IllegalArgumentException("User role must not be null");
        }
        User user = getUserById(id);
        user.setRole(role);
        return userRepository.save(user);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
