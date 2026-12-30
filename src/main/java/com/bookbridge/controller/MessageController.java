package com.bookbridge.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import javax.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bookbridge.model.Book;
import com.bookbridge.model.Chat;
import com.bookbridge.model.Message;
import com.bookbridge.model.User;
import com.bookbridge.service.BookService;
import com.bookbridge.service.ChatService;
import com.bookbridge.service.MessageService;
import com.bookbridge.service.UserService;

/**
 * Message REST endpoints under /api/messages plus the STOMP @MessageMapping for live chat.
 */
@RestController
@RequestMapping("/api/messages")
public class MessageController {
    
    @Autowired
    private MessageService messageService;
    
    @Autowired
    private ChatService chatService;
    
    @Autowired
    private UserService userService;
    
    @Autowired
    private BookService bookService;
    
    @Autowired
    private SimpMessagingTemplate messagingTemplate;
    
    /**
     * Lists a chat's messages; participants only.
     */
    @GetMapping("/chat/{chatId}")
    public ResponseEntity<?> getMessagesByChat(@PathVariable Long chatId, HttpSession session) {
        User currentUser = userService.getCurrentUser(session);
        
        if (currentUser == null) {
            Map<String, String> response = new HashMap<>();
            response.put("error", "Not authenticated");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }
        
        try {
            Chat chat = chatService.getChatById(chatId);
            
            // Check if the current user is part of the chat, comparing
            // ids null-safely so a legacy chat missing a participant
            // reads as not authorized instead of an NPE (400, no message).
            if (!isParticipant(chat.getUser1(), currentUser)
                    && !isParticipant(chat.getUser2(), currentUser)) {
                Map<String, String> response = new HashMap<>();
                response.put("error", "You are not authorized to view this chat");
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
            }
            
            List<Map<String, Object>> messages = messageService.getMessagesByChat(chat).stream()
                    .map(message -> convertToMessageResponse(message))
                    .collect(Collectors.toList());
            
            // Mark all messages as read
            messageService.markAllMessagesAsRead(chat, currentUser);
            
            return ResponseEntity.ok(messages);
        } catch (Exception e) {
            Map<String, String> response = new HashMap<>();
            response.put("error", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
    }
    
    /**
     * Sends a chat message over REST.
     */
    @PostMapping("/send")
    public ResponseEntity<?> sendMessage(
            @RequestParam("receiverId") Long receiverId,
            @RequestParam("content") String content,
            @RequestParam(value = "bookId", required = false) Long bookId,
            HttpSession session) {
        
        User currentUser = userService.getCurrentUser(session);
        
        if (currentUser == null) {
            Map<String, String> response = new HashMap<>();
            response.put("error", "Not authenticated");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }
        
        try {
            User receiver = userService.getUserById(receiverId);
            Book relatedBook = null;
            
            if (bookId != null) {
                relatedBook = bookService.getBookById(bookId);
            }
            
            Message message = messageService.sendMessage(currentUser, receiver, content, relatedBook);
            
            return ResponseEntity.status(HttpStatus.CREATED).body(convertToMessageResponse(message));
        } catch (Exception e) {
            Map<String, String> response = new HashMap<>();
            response.put("error", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
    }
    
    /**
     * Handles an incoming STOMP chat message over WebSocket.
     */
    @MessageMapping("/chat")
    public void processMessage(@Payload Map<String, Object> payload) {
        // A malformed STOMP payload (missing senderId/receiverId/content)
        // previously NPE'd on .toString() and was logged as the useless
        // 'Error processing WebSocket message: null'. Reject it up front
        // with a log line that says what was missing.
        if (payload == null || payload.get("senderId") == null
                || payload.get("receiverId") == null
                || payload.get("content") == null) {
            System.err.println("Ignoring WebSocket message with missing senderId, receiverId or content");
            return;
        }
        try {
            // Ids may arrive as padded strings (" 3 ") from form-style
            // clients; Long.valueOf rejects the spaces and the whole
            // message was dropped. Trim before parsing, and treat a
            // blank optional bookId as no book instead of an error.
            Long senderId = Long.valueOf(payload.get("senderId").toString().trim());
            Long receiverId = Long.valueOf(payload.get("receiverId").toString().trim());
            String content = payload.get("content").toString();
            String bookIdText = payload.get("bookId") != null
                    ? payload.get("bookId").toString().trim() : "";
            Long bookId = bookIdText.isEmpty() ? null : Long.valueOf(bookIdText);
            
            User sender = userService.getUserById(senderId);
            User receiver = userService.getUserById(receiverId);
            Book relatedBook = null;
            
            if (bookId != null) {
                relatedBook = bookService.getBookById(bookId);
            }
            
            Message message = messageService.sendMessage(sender, receiver, content, relatedBook);
            
            // Message is already sent to the receiver via WebSocket in the service
            // This is just for confirmation to the sender
            messagingTemplate.convertAndSendToUser(
                    sender.getUsername(),
                    "/queue/messages",
                    convertToMessageResponse(message));
        } catch (Exception e) {
            // Log the error
            System.err.println("Error processing WebSocket message: " + e.getMessage());
        }
    }
    
    /**
     * Marks a message as read; the receiver only.
     */
    @PutMapping("/{id}/read")
    public ResponseEntity<?> markMessageAsRead(@PathVariable Long id, HttpSession session) {
        User currentUser = userService.getCurrentUser(session);
        
        if (currentUser == null) {
            Map<String, String> response = new HashMap<>();
            response.put("error", "Not authenticated");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }
        
        try {
            Message message = messageService.markMessageAsRead(id, currentUser);
            
            return ResponseEntity.ok(convertToMessageResponse(message));
        } catch (Exception e) {
            Map<String, String> response = new HashMap<>();
            response.put("error", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
    }
    
    /**
     * Deletes a message; the sender only.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteMessage(@PathVariable Long id, HttpSession session) {
        User currentUser = userService.getCurrentUser(session);
        
        if (currentUser == null) {
            Map<String, String> response = new HashMap<>();
            response.put("error", "Not authenticated");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }
        
        try {
            messageService.deleteMessage(id, currentUser);
            
            Map<String, String> response = new HashMap<>();
            response.put("message", "Message deleted successfully");
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            Map<String, String> response = new HashMap<>();
            response.put("error", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
    }
    
    /**
     * Returns the logged-in user's unread message count.
     */
    @GetMapping("/unread-count")
    public ResponseEntity<?> getUnreadMessageCount(HttpSession session) {
        User currentUser = userService.getCurrentUser(session);
        
        if (currentUser == null) {
            Map<String, String> response = new HashMap<>();
            response.put("error", "Not authenticated");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }
        
        long unreadCount = messageService.countUnreadMessages(currentUser);
        
        Map<String, Object> response = new HashMap<>();
        response.put("unreadCount", unreadCount);
        
        return ResponseEntity.ok(response);
    }
    
    /**
     * Converts a message to its API response shape: flat fields plus nested
     * sender and receiver (id and username) maps, the chat id when the message
     * belongs to a chat, and the related book (id and title) when one is set.
     *
     * @param message the message to convert
     * @return the response map for the message
     */
    private Map<String, Object> convertToMessageResponse(Message message) {
        Map<String, Object> response = new HashMap<>();
        response.put("id", message.getId());
        
        // A legacy message may be missing a party; report null
        // id/username instead of NPE-ing the whole list.
        Map<String, Object> sender = new HashMap<>();
        sender.put("id", message.getSender() != null ? message.getSender().getId() : null);
        sender.put("username", message.getSender() != null ? message.getSender().getUsername() : null);
        response.put("sender", sender);
        
        Map<String, Object> receiver = new HashMap<>();
        receiver.put("id", message.getReceiver() != null ? message.getReceiver().getId() : null);
        receiver.put("username", message.getReceiver() != null ? message.getReceiver().getUsername() : null);
        response.put("receiver", receiver);
        
        response.put("content", message.getContent());
        response.put("sentAt", message.getSentAt());
        response.put("readAt", message.getReadAt());
        response.put("status", message.getStatus());
        
        if (message.getChat() != null) {
            response.put("chatId", message.getChat().getId());
        }
        
        if (message.getRelatedBook() != null) {
            Map<String, Object> book = new HashMap<>();
            book.put("id", message.getRelatedBook().getId());
            book.put("title", message.getRelatedBook().getTitle());
            response.put("relatedBook", book);
        }
        
        return response;
    }

    /**
     * Reports whether the given participant is the current user, comparing
     * ids null-safely so a missing participant simply does not match.
     */
    private static boolean isParticipant(User participant, User currentUser) {
        return participant != null && currentUser.getId() != null
                && currentUser.getId().equals(participant.getId());
    }
}
