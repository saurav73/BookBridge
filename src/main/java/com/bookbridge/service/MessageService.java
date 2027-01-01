package com.bookbridge.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bookbridge.exception.ResourceNotFoundException;
import com.bookbridge.model.Book;
import com.bookbridge.model.Chat;
import com.bookbridge.model.Message;
import com.bookbridge.model.MessageStatus;
import com.bookbridge.model.Notification;
import com.bookbridge.model.NotificationType;
import com.bookbridge.model.User;
import com.bookbridge.repository.ChatRepository;
import com.bookbridge.repository.MessageRepository;

@Service
/**
 * Business logic for individual chat messages within conversations.
 */
public class MessageService {
    
    @Autowired
    private MessageRepository messageRepository;
    
    @Autowired
    private ChatRepository chatRepository;
    
    @Autowired
    private NotificationService notificationService;
    
    @Autowired
    private SimpMessagingTemplate messagingTemplate;
    
    /**
     * Returns all messages in a chat, oldest first.
     *
     * @param chat the chat whose messages to list
     * @return the chat's messages ordered by sent time ascending
     */
    public List<Message> getMessagesByChat(Chat chat) {
        return messageRepository.findByChatOrderBySentAtAsc(chat);
    }
    
    /**
     * Finds a message by id, throwing when it does not exist.
     *
     * @param id the message id
     * @return the matching message
     * @throws ResourceNotFoundException if no message has the given id
     */
    public Message getMessageById(Long id) {
        return messageRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Message not found with id: " + id));
    }
    
    /**
     * Sends a message, reusing the existing chat between the users (and book) or
     * creating one, then notifies the receiver by notification and WebSocket.
     *
     * @param sender the user sending the message
     * @param receiver the user receiving the message
     * @param content the message text
     * @param relatedBook the book the conversation relates to, or null
     * @return the saved message
     * @throws IllegalArgumentException if the sender or receiver is null, both
     *         are the same user, or the content is null or blank
     */
    @Transactional
    public Message sendMessage(User sender, User receiver, String content, Book relatedBook) {
        if (sender == null || receiver == null) {
            throw new IllegalArgumentException("Message sender and receiver must not be null");
        }
        // This method creates the chat directly instead of going through
        // ChatService.saveChat, so without this check sending a message to
        // your own id still created a self-chat (plus a notification to
        // yourself) even though saveChat rejects self-chats. Compare ids
        // when both are persisted, identity otherwise.
        Long senderId = sender.getId();
        Long receiverId = receiver.getId();
        if (sender == receiver || (senderId != null && senderId.equals(receiverId))) {
            throw new IllegalArgumentException("You cannot send a message to yourself");
        }
        if (content == null || content.trim().isEmpty()) {
            throw new IllegalArgumentException("Message content must not be blank");
        }
        content = content.trim();

        // Find or create chat
        Chat chat;
        Optional<Chat> existingChat;
        
        if (relatedBook != null) {
            existingChat = chatRepository.findByUsersAndBook(sender, receiver, relatedBook);
        } else {
            existingChat = chatRepository.findByUsers(sender, receiver);
        }
        
        if (existingChat.isPresent()) {
            chat = existingChat.get();
        } else {
            chat = new Chat();
            chat.setUser1(sender);
            chat.setUser2(receiver);
            chat.setCreatedAt(LocalDateTime.now());
            
            if (relatedBook != null) {
                chat.setRelatedBook(relatedBook);
            }
            
            chat = chatRepository.save(chat);
        }
        
        // Create and save message
        Message message = new Message();
        message.setSender(sender);
        message.setReceiver(receiver);
        message.setContent(content);
        message.setSentAt(LocalDateTime.now());
        message.setStatus(MessageStatus.SENT);
        message.setChat(chat);
        
        if (relatedBook != null) {
            message.setRelatedBook(relatedBook);
        }
        
        message = messageRepository.save(message);
        
        // Update chat's last message time
        chat.setLastMessageAt(LocalDateTime.now());
        chatRepository.save(chat);
        
        // Create notification for receiver
        String notificationMessage = sender.getUsername() + " sent you a message";
        Notification notification = new Notification();
        notification.setUser(receiver);
        notification.setMessage(notificationMessage);
        notification.setType(NotificationType.NEW_MESSAGE);
        notification.setLink("/chats/" + chat.getId());
        notificationService.createNotification(notification);
        
        // Send real-time notification via WebSocket, when the receiver
        // has a usable username to address it to. A legacy row with a
        // null/blank username made convertAndSendToUser throw, which
        // rolled back the saved message and its notification; both are
        // still readable through the REST endpoints either way. This
        // mirrors the guard NotificationService already applies.
        String receiverUsername = receiver.getUsername();
        if (receiverUsername != null && !receiverUsername.trim().isEmpty()) {
            messagingTemplate.convertAndSendToUser(
                    receiverUsername.trim(),
                    "/queue/messages",
                    message);
        }
        
        return message;
    }
    
    /**
     * Marks a single message as read, allowed only for its receiver.
     *
     * @param id the message id
     * @param currentUser the user requesting the change
     * @return the updated message, or unchanged if already read
     * @throws IllegalStateException if the user is not the message receiver
     */
    @Transactional
    public Message markMessageAsRead(Long id, User currentUser) {
        requireCurrentUser(currentUser);
        Message message = getMessageById(id);

        // Check if the current user is the receiver of the message
        // (null-safely: a legacy message with no receiver is not theirs)
        if (!isUser(message.getReceiver(), currentUser)) {
            throw new IllegalStateException("You are not authorized to mark this message as read");
        }
        
        if (message.getReadAt() == null) {
            message.setReadAt(LocalDateTime.now());
            message.setStatus(MessageStatus.READ);
            return messageRepository.save(message);
        }
        
        return message;
    }
    
    /**
     * Marks every unread message received by the current user in a chat as read.
     *
     * @param chat the chat to sweep
     * @param currentUser the user whose received messages become read
     */
    @Transactional
    public void markAllMessagesAsRead(Chat chat, User currentUser) {
        if (chat == null) {
            throw new IllegalArgumentException("Chat must not be null");
        }
        requireCurrentUser(currentUser);
        List<Message> messages = messageRepository.findByChatOrderBySentAtAsc(chat);

        for (Message message : messages) {
            if (isUser(message.getReceiver(), currentUser) && message.getReadAt() == null) {
                message.setReadAt(LocalDateTime.now());
                message.setStatus(MessageStatus.READ);
                messageRepository.save(message);
            }
        }
    }
    
    /**
     * Counts the messages the given user received but has not read.
     *
     * @param user the user to count for
     * @return the number of unread received messages
     */
    public long countUnreadMessages(User user) {
        return messageRepository.countUnreadMessages(user);
    }
    
    /**
     * Deletes a message, allowed only for its sender.
     *
     * @param id the message id
     * @param currentUser the user requesting the deletion
     * @throws IllegalStateException if the user is not the message sender
     */
    @Transactional
    public void deleteMessage(Long id, User currentUser) {
        requireCurrentUser(currentUser);
        Message message = getMessageById(id);

        // Check if the current user is the sender of the message (null-safely)
        if (!isUser(message.getSender(), currentUser)) {
            throw new IllegalStateException("You are not authorized to delete this message");
        }
        
        messageRepository.delete(message);
    }

    /**
     * Rejects a null or unpersisted current user up front instead of
     * NPE-ing on the authorization id comparison.
     */
    private void requireCurrentUser(User currentUser) {
        if (currentUser == null || currentUser.getId() == null) {
            throw new IllegalArgumentException("Current user must not be null");
        }
    }

    /**
     * Whether the two users are the same persisted user, comparing ids
     * null-safely so a message with a missing sender/receiver simply
     * does not match instead of throwing a NullPointerException.
     */
    private boolean isUser(User user, User currentUser) {
        return user != null
                && currentUser != null
                && currentUser.getId() != null
                && currentUser.getId().equals(user.getId());
    }
}
