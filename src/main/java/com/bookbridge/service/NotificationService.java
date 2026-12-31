package com.bookbridge.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bookbridge.exception.ResourceNotFoundException;
import com.bookbridge.model.Notification;
import com.bookbridge.model.NotificationType;
import com.bookbridge.model.User;
import com.bookbridge.repository.NotificationRepository;

@Service
/**
 * Business logic for user notifications, including unread tracking.
 */
public class NotificationService {
    
    @Autowired
    private NotificationRepository notificationRepository;
    
    @Autowired
    private SimpMessagingTemplate messagingTemplate;
    
    /**
     * Returns all notifications for a user, newest first.
     *
     * @param user the user whose notifications to list
     * @return the user's notifications ordered by creation time descending
     */
    public List<Notification> getNotificationsByUser(User user) {
        return notificationRepository.findByUserOrderByCreatedAtDesc(user);
    }
    
    /**
     * Returns the unread notifications for a user, newest first.
     *
     * @param user the user whose unread notifications to list
     * @return the user's unread notifications ordered by creation time descending
     */
    public List<Notification> getUnreadNotificationsByUser(User user) {
        return notificationRepository.findByUserAndReadOrderByCreatedAtDesc(user, false);
    }
    
    /**
     * Finds a notification by id, throwing when it does not exist.
     *
     * @param id the notification id
     * @return the matching notification
     * @throws ResourceNotFoundException if no notification has the given id
     */
    public Notification getNotificationById(Long id) {
        return notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with id: " + id));
    }
    
    /**
     * Counts the unread notifications of the given user.
     *
     * @param user the user to count for
     * @return the number of unread notifications
     */
    public long countUnreadNotifications(User user) {
        return notificationRepository.countByUserAndRead(user, false);
    }
    
    /**
     * Persists a notification as unread and pushes it to the user over WebSocket.
     *
     * @param notification the notification to create
     * @return the saved notification
     * @throws IllegalArgumentException if the notification, its recipient,
     *         its type or its message is null or blank
     */
    @Transactional
    public Notification createNotification(Notification notification) {
        // The type column has no NOT NULL constraint, so a caller that
        // forgot setType persisted a notification matching no type filter.
        // Every current caller sets one; reject null at this boundary.
        if (notification == null || notification.getUser() == null
                || notification.getType() == null
                || notification.getMessage() == null
                || notification.getMessage().trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Notification recipient, type and message must not be blank");
        }
        notification.setMessage(notification.getMessage().trim());
        // Store the link trimmed, with a blank link as null, so clients
        // do not navigate to a whitespace-only path.
        if (notification.getLink() != null) {
            String link = notification.getLink().trim();
            notification.setLink(link.isEmpty() ? null : link);
        }

        notification.setCreatedAt(LocalDateTime.now());
        notification.setRead(false);
        
        Notification savedNotification = notificationRepository.save(notification);
        
        // Send real-time notification via WebSocket, when the recipient
        // has a usable username to address it to. A legacy row with a
        // null/blank username made convertAndSendToUser throw, which
        // rolled back the saved notification (and the message or
        // transaction that triggered it); the stored notification is
        // still readable through the REST endpoints either way.
        String username = notification.getUser().getUsername();
        if (username != null && !username.trim().isEmpty()) {
            messagingTemplate.convertAndSendToUser(
                    username.trim(),
                    "/queue/notifications",
                    savedNotification);
        }
        
        return savedNotification;
    }
    
    /**
     * Marks a single notification as read, allowed only for its recipient.
     *
     * @param id the notification id
     * @param currentUser the user requesting the change
     * @return the updated notification, or unchanged if already read
     * @throws IllegalArgumentException if the current user is null
     * @throws IllegalStateException if the user is not the recipient
     */
    @Transactional
    public Notification markNotificationAsRead(Long id, User currentUser) {
        requireCurrentUser(currentUser);
        Notification notification = getNotificationById(id);

        // Check if the current user is the recipient of the notification,
        // comparing ids null-safely: a legacy notification with no
        // recipient (or an unpersisted recipient id) must read as "not
        // authorized", not throw a NullPointerException.
        if (!isRecipient(notification, currentUser)) {
            throw new IllegalStateException("You are not authorized to mark this notification as read");
        }
        
        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(LocalDateTime.now());
            return notificationRepository.save(notification);
        }
        
        return notification;
    }
    
    /**
     * Marks every unread notification of the given user as read.
     *
     * @param user the user whose notifications become read
     * @throws IllegalArgumentException if the user is null
     */
    @Transactional
    public void markAllNotificationsAsRead(User user) {
        requireCurrentUser(user);
        List<Notification> unreadNotifications = notificationRepository.findByUserAndReadOrderByCreatedAtDesc(user, false);
        
        for (Notification notification : unreadNotifications) {
            notification.setRead(true);
            notification.setReadAt(LocalDateTime.now());
            notificationRepository.save(notification);
        }
    }
    
    /**
     * Deletes a notification, allowed only for its recipient.
     *
     * @param id the notification id
     * @param currentUser the user requesting the deletion
     * @throws IllegalArgumentException if the current user is null
     * @throws IllegalStateException if the user is not the recipient
     */
    @Transactional
    public void deleteNotification(Long id, User currentUser) {
        requireCurrentUser(currentUser);
        Notification notification = getNotificationById(id);

        // Null-safe recipient check, as in markNotificationAsRead.
        if (!isRecipient(notification, currentUser)) {
            throw new IllegalStateException("You are not authorized to delete this notification");
        }
        
        notificationRepository.delete(notification);
    }
    
    /**
     * Creates a system notification for a user without custom payload details.
     *
     * @param user the user to notify
     * @param message the notification text
     * @param link the in-app link the notification points to
     */
    @Transactional
    public void createSystemNotification(User user, String message, String link) {
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setMessage(message);
        notification.setType(NotificationType.SYSTEM);
        notification.setLink(link);
        
        createNotification(notification);
    }

    /**
     * Rejects a null or unpersisted current user up front, instead of
     * NPE-ing on the recipient comparison or querying by a null user.
     *
     * @param currentUser the user to check
     * @throws IllegalArgumentException if the user or its id is null
     */
    private static void requireCurrentUser(User currentUser) {
        if (currentUser == null || currentUser.getId() == null) {
            throw new IllegalArgumentException("Current user must not be null");
        }
    }

    /**
     * Reports whether the current user is the notification's recipient,
     * comparing ids null-safely so a missing recipient simply does not
     * match. The current user must already be validated non-null.
     *
     * @param notification the notification to check
     * @param currentUser the validated current user
     * @return true when the current user is the recipient
     */
    private static boolean isRecipient(Notification notification, User currentUser) {
        return notification.getUser() != null
                && currentUser.getId().equals(notification.getUser().getId());
    }
}
