package com.bookbridge.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bookbridge.exception.ResourceAlreadyExistsException;
import com.bookbridge.exception.ResourceNotFoundException;
import com.bookbridge.model.Category;
import com.bookbridge.repository.CategoryRepository;

@Service
/**
 * Business logic for book categories used to organize listings.
 */
public class CategoryService {
    
    @Autowired
    private CategoryRepository categoryRepository;
    
    /**
     * Returns all book categories.
     *
     * @return all categories
     */
    public List<Category> getAllCategories() {
        return categoryRepository.findAll();
    }
    
    /**
     * Finds a category by id, throwing when it does not exist.
     *
     * @param id the category id
     * @return the matching category
     * @throws ResourceNotFoundException if no category has the given id
     */
    public Category getCategoryById(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with id: " + id));
    }
    
    /**
     * Finds a category by name, throwing when it does not exist.
     *
     * @param name the category name
     * @return the matching category
     * @throws ResourceNotFoundException if no category has the given name
     * @throws IllegalArgumentException if the name is null or blank
     */
    public Category getCategoryByName(String name) {
        // Create/update store names trimmed, so trim on lookup too:
        // ' Fiction ' previously reported an existing category as
        // missing, and a blank name did a pointless repository lookup.
        String normalizedName = requireNonBlankName(name);
        return categoryRepository.findByName(normalizedName)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with name: " + normalizedName));
    }
    
    /**
     * Creates a category, rejecting duplicate names.
     *
     * @param category the category to create
     * @return the saved category
     * @throws ResourceAlreadyExistsException if the name is already taken
     * @throws IllegalArgumentException if the category is null or its name is blank
     */
    @Transactional
    public Category createCategory(Category category) {
        if (category == null) {
            throw new IllegalArgumentException("Category must not be null");
        }
        category.setName(requireNonBlankName(category.getName()));
        category.setDescription(normalizeDescription(category.getDescription()));
        if (categoryRepository.existsByName(category.getName())) {
            throw new ResourceAlreadyExistsException("Category with name " + category.getName() + " already exists");
        }
        
        return categoryRepository.save(category);
    }
    
    /**
     * Updates a category's name and description, rejecting duplicate names.
     *
     * @param id the category id
     * @param categoryDetails the new field values
     * @return the updated category
     * @throws ResourceAlreadyExistsException if the new name is already taken
     * @throws IllegalArgumentException if the details are null or a provided name is blank
     */
    @Transactional
    public Category updateCategory(Long id, Category categoryDetails) {
        if (categoryDetails == null) {
            throw new IllegalArgumentException("Category details must not be null");
        }
        Category category = getCategoryById(id);
        
        if (categoryDetails.getName() != null) {
            String newName = requireNonBlankName(categoryDetails.getName());
            if (!newName.equals(category.getName())) {
                if (categoryRepository.existsByName(newName)) {
                    throw new ResourceAlreadyExistsException("Category with name " + newName + " already exists");
                }
                category.setName(newName);
            }
        }
        
        if (categoryDetails.getDescription() != null) {
            // A provided blank description clears the stored one instead
            // of persisting whitespace; null still means leave unchanged.
            category.setDescription(normalizeDescription(categoryDetails.getDescription()));
        }
        
        return categoryRepository.save(category);
    }
    
    /**
     * Deletes a category.
     *
     * @param id the category id
     */
    @Transactional
    public void deleteCategory(Long id) {
        Category category = getCategoryById(id);
        categoryRepository.delete(category);
    }

    /**
     * Returns the trimmed name, rejecting null or blank input so a category
     * cannot be created or renamed to an empty/whitespace-only name (which
     * also made the duplicate check compare untrimmed values).
     *
     * @param name the name to check
     * @return the trimmed name
     * @throws IllegalArgumentException if the name is null or blank
     */
    private String requireNonBlankName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Category name must not be blank");
        }
        return name.trim();
    }

    /**
     * Returns the trimmed description, or null when it is null or blank,
     * so a whitespace-only description is never stored as-is.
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
}
