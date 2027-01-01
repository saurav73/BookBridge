package com.bookbridge.service;

import java.time.LocalDateTime;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.bookbridge.exception.ResourceNotFoundException;
import com.bookbridge.model.Book;
import com.bookbridge.model.BookCondition;
import com.bookbridge.model.BookStatus;
import com.bookbridge.model.Category;
import com.bookbridge.model.ListingType;
import com.bookbridge.model.User;
import com.bookbridge.repository.BookRepository;
import com.bookbridge.repository.CategoryRepository;
import com.bookbridge.util.FileStorageService;

@Service
/**
 * Business logic for book listings: browsing, lookup, and managing the book catalog.
 */
public class BookService {
    
    @Autowired
    private BookRepository bookRepository;
    
    @Autowired
    private CategoryRepository categoryRepository;
    
    @Autowired
    private FileStorageService fileStorageService;
    
    /**
     * Returns a paginated list of all books.
     *
     * @param pageable the pagination and sorting request
     * @return the requested page of books
     */
    public Page<Book> getAllBooks(Pageable pageable) {
        return bookRepository.findAll(pageable);
    }
    
    /**
     * Finds a book by id, throwing when it does not exist.
     *
     * @param id the book id
     * @return the matching book
     * @throws ResourceNotFoundException if no book has the given id
     */
    public Book getBookById(Long id) {
        return bookRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Book not found with id: " + id));
    }
    
    /**
     * Returns all books owned by the given user.
     *
     * @param owner the book owner
     * @return the owner's books
     */
    public List<Book> getBooksByOwner(User owner) {
        return bookRepository.findByOwner(owner);
    }
    
    /**
     * Returns a paginated list of the books owned by the given user.
     *
     * @param owner the book owner
     * @param pageable the pagination and sorting request
     * @return the requested page of the owner's books
     */
    public Page<Book> getBooksByOwner(User owner, Pageable pageable) {
        return bookRepository.findByOwner(owner, pageable);
    }
    
    /**
     * Returns all books in the given category.
     *
     * @param category the category
     * @return matching books
     */
    public List<Book> getBooksByCategory(Category category) {
        return bookRepository.findByCategory(category);
    }
    
    /**
     * Returns all books offered under the given listing type.
     *
     * @param listingType the listing type
     * @return matching books
     */
    public List<Book> getBooksByListingType(ListingType listingType) {
        return bookRepository.findByListingType(listingType);
    }
    
    /**
     * Returns all books in the given physical condition.
     *
     * @param condition the book condition
     * @return matching books
     */
    public List<Book> getBooksByCondition(BookCondition condition) {
        return bookRepository.findByCondition(condition);
    }
    
    /**
     * Returns all books with the given availability status.
     *
     * @param status the book status
     * @return matching books
     */
    public List<Book> getBooksByStatus(BookStatus status) {
        return bookRepository.findByStatus(status);
    }
    
    /**
     * Returns all books matching the given status and listing type.
     *
     * @param status the book status
     * @param listingType the listing type
     * @return matching books
     */
    public List<Book> getBooksByStatusAndListingType(BookStatus status, ListingType listingType) {
        return bookRepository.findByStatusAndListingType(status, listingType);
    }
    
    /**
     * Searches books by a free-text keyword against title and author.
     *
     * @param keyword the search keyword
     * @return matching books
     */
    public List<Book> searchBooksByKeyword(String keyword) {
        // Same normalization as advancedSearch: the query matches with
        // LIKE CONCAT('%', :keyword, '%') and has no null guard, so a
        // null keyword made the CONCAT null and the search silently
        // returned nothing; trim so ' dune ' matches stored titles.
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        return bookRepository.searchByKeyword(normalizedKeyword);
    }
    
    /**
     * Searches books by any combination of keyword, category, condition, listing
     * type, and price range. Null filters are ignored.
     *
     * @param keyword optional free-text keyword
     * @param categoryId optional category id
     * @param condition optional book condition
     * @param listingType optional listing type
     * @param minPrice optional minimum price
     * @param maxPrice optional maximum price
     * @param pageable the pagination and sorting request
     * @return the requested page of matching books
     * @throws IllegalArgumentException if a price bound is NaN or infinite,
     *         the minimum exceeds the maximum, or the category id names
     *         no existing category
     */
    public Page<Book> advancedSearch(
            String keyword,
            Long categoryId,
            BookCondition condition,
            ListingType listingType,
            Double minPrice,
            Double maxPrice,
            Pageable pageable) {

        // 'minPrice=NaN' parses as a Double, and every comparison against
        // NaN is false, so it (like swapped bounds) silently returned an
        // empty page that looks like 'no books match' instead of telling
        // the caller the range itself is invalid.
        if ((minPrice != null && (minPrice.isNaN() || minPrice.isInfinite()))
                || (maxPrice != null && (maxPrice.isNaN() || maxPrice.isInfinite()))) {
            throw new IllegalArgumentException("Price bounds must be finite numbers");
        }
        if (minPrice != null && maxPrice != null && minPrice > maxPrice) {
            throw new IllegalArgumentException("Minimum price must not exceed maximum price");
        }

        // The query matches the keyword with LIKE CONCAT('%', :keyword, '%')
        // and has no null guard (unlike the other filters): a null keyword
        // makes the CONCAT null, so the LIKE is never true and a
        // filter-only search silently returned an empty page, despite the
        // documented 'null filters are ignored'. Normalize null/blank to
        // the empty keyword the controller defaults to, and trim so
        // ' dune ' matches the trimmed stored titles/authors.
        String normalizedKeyword = keyword == null ? "" : keyword.trim();

        Category category = null;
        if (categoryId != null) {
            // An unknown category id used to fall back to a null filter,
            // so search?categoryId=999 silently returned every book
            // instead of telling the caller the category does not exist.
            // The controller maps IllegalArgumentException to 400.
            category = categoryRepository.findById(categoryId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Category not found with id: " + categoryId));
        }
        
        return bookRepository.advancedSearch(
                normalizedKeyword,
                category,
                condition,
                listingType,
                minPrice,
                maxPrice,
                pageable);
    }
    
    /**
     * Creates a new book listing owned by the given user, storing an optional cover image.
     *
     * @param book the book to create
     * @param image optional cover image, may be null or empty
     * @param owner the listing owner
     * @return the saved book
     * @throws IllegalArgumentException if the book or owner is null, the
     *         title/author is blank, the category, condition or listing
     *         type is null, or the price is invalid
     */
    @Transactional
    public Book createBook(Book book, MultipartFile image, User owner) {
        // A null book NPE'd below, and a null owner was persisted as an
        // orphan listing no one could update or delete (both check the
        // owner id); reject both at the service boundary instead.
        if (book == null || owner == null) {
            throw new IllegalArgumentException("Book and owner must not be null");
        }
        // Required request params can still arrive blank ("title="), and a
        // negative or NaN price would poison search price bounds; reject
        // both here so the controller returns 400 instead of saving them.
        book.setTitle(requireNonBlank(book.getTitle(), "Title"));
        book.setAuthor(requireNonBlank(book.getAuthor(), "Author"));
        // Category, condition and listing type are required request
        // params, but their columns are nullable: a null here was stored
        // and the listing then matched no category/condition/listing-type
        // search filter. (Update stays partial: null there means leave
        // unchanged.)
        if (book.getCategory() == null || book.getCondition() == null
                || book.getListingType() == null) {
            throw new IllegalArgumentException(
                    "Book category, condition and listing type must not be null");
        }
        book.setDescription(normalizeDescription(book.getDescription()));
        requireValidPrice(book.getPrice());

        book.setOwner(owner);
        book.setCreatedAt(LocalDateTime.now());
        book.setUpdatedAt(LocalDateTime.now());
        book.setStatus(BookStatus.AVAILABLE);
        
        // Store book image if provided
        if (image != null && !image.isEmpty()) {
            String imagePath = fileStorageService.storeFile(image, "book_images");
            book.setImagePath(imagePath);
        }
        
        return bookRepository.save(book);
    }
    
    /**
     * Updates a book's details, allowed only for its owner, replacing the cover
     * image only when a new file is provided.
     *
     * @param id the book id
     * @param bookDetails the new field values
     * @param image optional replacement cover image, may be null or empty
     * @param currentUser the user requesting the change; must be the owner
     * @return the updated book
     * @throws IllegalStateException if the user is not the book owner
     */
    @Transactional
    public Book updateBook(Long id, Book bookDetails, MultipartFile image, User currentUser) {
        if (bookDetails == null || currentUser == null || currentUser.getId() == null) {
            throw new IllegalArgumentException("Book details and current user must not be null");
        }
        Book book = getBookById(id);

        // Check if the current user is the owner of the book (null-safely:
        // a legacy listing with no owner reads as not authorized, not NPE)
        if (!isOwner(book, currentUser)) {
            throw new IllegalStateException("You are not authorized to update this book");
        }
        
        if (bookDetails.getTitle() != null) {
            book.setTitle(requireNonBlank(bookDetails.getTitle(), "Title"));
        }

        if (bookDetails.getAuthor() != null) {
            book.setAuthor(requireNonBlank(bookDetails.getAuthor(), "Author"));
        }
        
        if (bookDetails.getCategory() != null) {
            book.setCategory(bookDetails.getCategory());
        }
        
        if (bookDetails.getCondition() != null) {
            book.setCondition(bookDetails.getCondition());
        }
        
        if (bookDetails.getListingType() != null) {
            book.setListingType(bookDetails.getListingType());
        }
        
        if (bookDetails.getPrice() != null) {
            requireValidPrice(bookDetails.getPrice());
            book.setPrice(bookDetails.getPrice());
        }
        
        if (bookDetails.getDescription() != null) {
            // A provided blank description clears the stored one instead
            // of persisting whitespace; null still means leave unchanged.
            book.setDescription(normalizeDescription(bookDetails.getDescription()));
        }
        
        // Update book image if provided
        if (image != null && !image.isEmpty()) {
            // Delete old image if exists
            if (book.getImagePath() != null) {
                fileStorageService.deleteFile(book.getImagePath());
            }
            
            String imagePath = fileStorageService.storeFile(image, "book_images");
            book.setImagePath(imagePath);
        }
        
        book.setUpdatedAt(LocalDateTime.now());
        
        return bookRepository.save(book);
    }
    
    /**
     * Deletes a book listing when the requester is its owner, removing the stored
     * cover image first.
     *
     * @param id the book id
     * @param currentUser the user requesting the deletion; must be the owner
     * @throws IllegalStateException if the user is not the book owner
     */
    @Transactional
    public void deleteBook(Long id, User currentUser) {
        if (currentUser == null || currentUser.getId() == null) {
            throw new IllegalArgumentException("Current user must not be null");
        }
        Book book = getBookById(id);

        // Check if the current user is the owner of the book (null-safely)
        if (!isOwner(book, currentUser)) {
            throw new IllegalStateException("You are not authorized to delete this book");
        }
        
        // Delete book image if exists
        if (book.getImagePath() != null) {
            fileStorageService.deleteFile(book.getImagePath());
        }
        
        bookRepository.delete(book);
    }
    
    /**
     * Changes a book's availability status, e.g. as transactions progress.
     *
     * @param id the book id
     * @param status the new status
     * @return the updated book
     * @throws IllegalArgumentException if the status is null
     */
    @Transactional
    public Book updateBookStatus(Long id, BookStatus status) {
        // The status column has no NOT NULL constraint, so a null here was
        // persisted and the book then matched no status filter (invisible
        // in browse/search) instead of the request being rejected.
        if (status == null) {
            throw new IllegalArgumentException("Book status must not be null");
        }
        Book book = getBookById(id);
        book.setStatus(status);
        book.setUpdatedAt(LocalDateTime.now());
        return bookRepository.save(book);
    }

    /**
     * Whether the user owns the book, comparing ids null-safely so a
     * listing with a missing owner (or an unpersisted user) is simply
     * not owned instead of throwing a NullPointerException.
     */
    private boolean isOwner(Book book, User currentUser) {
        return book.getOwner() != null
                && currentUser != null
                && currentUser.getId() != null
                && currentUser.getId().equals(book.getOwner().getId());
    }

    /**
     * Returns the trimmed value, rejecting null or blank input.
     *
     * @param value the value to check
     * @param field the field name used in the error message
     * @return the trimmed value
     * @throws IllegalArgumentException if the value is null or blank
     */
    private String requireNonBlank(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value.trim();
    }

    /**
     * Returns the trimmed description, or null when it is null or blank,
     * so a whitespace-only description is never stored as-is. Title and
     * author were already trimmed; the description was saved raw.
     *
     * @param description the description to normalize, may be null
     * @return the trimmed description, or null
     */
    private String normalizeDescription(String description) {
        if (description == null || description.trim().isEmpty()) {
            return null;
        }
        return description.trim();
    }

    /**
     * Rejects a negative, NaN or infinite price; null (no price, e.g. a
     * donation listing) is allowed.
     *
     * @param price the price to check, may be null
     * @throws IllegalArgumentException if the price is not a usable amount
     */
    private void requireValidPrice(Double price) {
        if (price != null && (price < 0 || price.isNaN() || price.isInfinite())) {
            throw new IllegalArgumentException("Price must not be negative");
        }
    }
}
