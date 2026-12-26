package com.bookbridge.controller;

import java.util.HashMap;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bookbridge.model.BookStatus;
import com.bookbridge.model.ListingType;
import com.bookbridge.model.TransactionStatus;
import com.bookbridge.model.TransactionType;
import com.bookbridge.repository.BookRepository;
import com.bookbridge.repository.TransactionRepository;
import com.bookbridge.repository.UserRepository;
import com.bookbridge.service.UserService;

/**
 * Admin panel endpoints (user/book moderation) under /api/admin.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {
    
    @Autowired
    private UserService userService;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private BookRepository bookRepository;
    
    @Autowired
    private TransactionRepository transactionRepository;
    
    /**
     * Returns admin dashboard statistics; requires the ADMIN role.
     */
    @GetMapping("/dashboard")
    public ResponseEntity<?> getDashboardStats(HttpSession session) {
        if (!userService.isAdmin(session)) {
            Map<String, String> response = new HashMap<>();
            response.put("error", "Unauthorized access");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
        }
        
        Map<String, Object> stats = new HashMap<>();
        
        // User stats
        stats.put("totalUsers", userRepository.count());
        
        // Book stats
        stats.put("totalBooks", bookRepository.count());
        stats.put("availableBooks", bookRepository.countByStatus(BookStatus.AVAILABLE));
        stats.put("soldBooks", bookRepository.countByStatus(BookStatus.SOLD));
        stats.put("exchangedBooks", bookRepository.countByStatus(BookStatus.EXCHANGED));
        stats.put("donatedBooks", bookRepository.countByStatus(BookStatus.DONATED));
        
        // Books by listing type
        stats.put("booksForSale", bookRepository.countByListingType(ListingType.SELL));
        stats.put("booksForExchange", bookRepository.countByListingType(ListingType.EXCHANGE));
        stats.put("booksForDonation", bookRepository.countByListingType(ListingType.DONATE));
        
        // Transaction stats
        stats.put("totalTransactions", transactionRepository.count());
        stats.put("pendingTransactions", transactionRepository.countByStatus(TransactionStatus.PENDING));
        stats.put("completedTransactions", transactionRepository.countByStatus(TransactionStatus.COMPLETED));
        
        // Transactions by type
        stats.put("saleTransactions", transactionRepository.countByType(TransactionType.SALE));
        stats.put("exchangeTransactions", transactionRepository.countByType(TransactionType.EXCHANGE));
        stats.put("donationTransactions", transactionRepository.countByType(TransactionType.DONATION));
        
        return ResponseEntity.ok(stats);
    }
}
