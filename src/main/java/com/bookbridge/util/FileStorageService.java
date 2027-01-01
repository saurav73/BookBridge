package com.bookbridge.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.bookbridge.exception.FileStorageException;

/**
 * Stores uploaded book photos under the configured upload dir and resolves/deletes them.
 */
@Service
public class FileStorageService {
    
    private final Path fileStorageLocation;
    
    /**
     * Initializes the storage root under the configured upload directory, creating
     * it when it does not exist.
     *
     * @param uploadDir the upload directory, defaults to "uploads"
     */
    public FileStorageService(@Value("${file.upload-dir:uploads}") String uploadDir) {
        // A blank file.upload-dir (e.g. an empty environment override)
        // resolved Paths.get("") to the working directory itself, so
        // uploads were stored loose in the app root instead of failing
        // fast with a clear configuration error. Trim so a padded value
        // does not create a directory with spaces in its name.
        if (uploadDir == null || uploadDir.trim().isEmpty()) {
            throw new FileStorageException("file.upload-dir must not be blank");
        }
        this.fileStorageLocation = Paths.get(uploadDir.trim())
                .toAbsolutePath()
                .normalize();
        
        try {
            Files.createDirectories(this.fileStorageLocation);
        } catch (IOException ex) {
            throw new FileStorageException("Could not create the directory where the uploaded files will be stored", ex);
        }
    }
    
    /**
     * Stores an uploaded file under the given subdirectory with a generated unique
     * name.
     *
     * @param file the uploaded file
     * @param subDirectory the subdirectory under the upload root
     * @return the stored file's path relative to the upload root
     * @throws FileStorageException if the file is null/empty, the
     *         subdirectory is blank, or the file cannot be stored
     */
    public String storeFile(MultipartFile file, String subDirectory) {
        // Callers guard with isEmpty() today, but the service itself stored
        // a 0-byte file (and saved its path on the book/user) for an empty
        // upload and threw a raw NullPointerException for a null file or
        // subdirectory instead of the documented FileStorageException.
        if (file == null || file.isEmpty()) {
            throw new FileStorageException("Cannot store an empty file");
        }
        if (subDirectory == null || subDirectory.trim().isEmpty()) {
            throw new FileStorageException("Storage subdirectory must not be blank");
        }
        try {
            // Create subdirectory if it doesn't exist; it must stay under the
            // upload root (a "../" segment must not escape it)
            Path subDirectoryPath = resolveInsideUploadRoot(subDirectory);
            if (!Files.exists(subDirectoryPath)) {
                Files.createDirectories(subDirectoryPath);
            }

            // Generate a unique file name. Keep only a plain alphanumeric
            // extension: the raw suffix of a crafted name such as
            // "photo./../../evil" would otherwise carry path separators
            // into the stored file name.
            String originalFileName = file.getOriginalFilename();
            String fileExtension = "";

            if (originalFileName != null && originalFileName.contains(".")) {
                String suffix = originalFileName.substring(originalFileName.lastIndexOf(".") + 1);
                if (suffix.matches("[A-Za-z0-9]{1,10}")) {
                    fileExtension = "." + suffix;
                }
            }
            
            String fileName = UUID.randomUUID().toString() + fileExtension;
            
            // Copy file to the target location
            Path targetLocation = subDirectoryPath.resolve(fileName);
            
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetLocation, StandardCopyOption.REPLACE_EXISTING);
            }
            
            // Return the path relative to the upload root, derived from
            // where the file actually landed. Echoing the raw
            // subDirectory back preserved "./" or "a/../a" segments,
            // doubled the slash for a trailing-slash subdirectory, and
            // would have stored an absolute filesystem path if an
            // absolute subdirectory inside the root was ever passed.
            return this.fileStorageLocation.relativize(targetLocation)
                    .toString()
                    .replace('\\', '/');
        } catch (IOException ex) {
            throw new FileStorageException("Could not store file. Please try again!", ex);
        }
    }
    
    /**
     * Deletes the stored file at the given relative path, if it exists.
     *
     * @param filePath the file's path relative to the upload root
     * @throws FileStorageException if the file cannot be deleted
     */
    public void deleteFile(String filePath) {
        // Blank counts as no stored file, same as null/empty: there is
        // nothing to delete, and the resolver below rejects blank paths.
        if (filePath == null || filePath.trim().isEmpty()) {
            return;
        }
        try {
            Path resolved = resolveInsideUploadRoot(filePath);
            // A stored path naming a directory (for example a corrupt
            // image path of "book_images") is not a stored file:
            // deleteIfExists removed the empty upload subdirectory, or
            // threw DirectoryNotEmptyException and blocked the book or
            // user deletion that triggered this cleanup.
            if (!Files.isDirectory(resolved)) {
                Files.deleteIfExists(resolved);
            }
        } catch (IOException ex) {
            throw new FileStorageException("Could not delete file. Please try again!", ex);
        }
    }
    
    /**
     * Resolves the absolute path of the stored file at the given relative path.
     *
     * @param filePath the file's path relative to the upload root
     * @return the absolute path of the stored file
     */
    public Path getFilePath(String filePath) {
        return resolveInsideUploadRoot(filePath);
    }

    /**
     * Resolves a path relative to the upload root, rejecting anything that
     * would escape it (for example a stored path containing "../" segments,
     * which deleteFile would otherwise happily delete outside the root).
     *
     * @param relativePath the path relative to the upload root
     * @return the normalized absolute path inside the upload root
     * @throws FileStorageException if the path is null/blank, escapes the
     *         upload root, or resolves to the upload root itself
     */
    private Path resolveInsideUploadRoot(String relativePath) {
        // A null path NPE-d inside resolve(), and "." (or "a/..") resolved
        // to the upload root itself, so deleteFile(".") could delete the
        // (empty) upload root and getFilePath(".") returned the root
        // directory as if it were a stored file. Stored paths always name
        // a file or subdirectory below the root, never the root itself.
        if (relativePath == null || relativePath.trim().isEmpty()) {
            throw new FileStorageException("Invalid file path: " + relativePath);
        }
        Path resolved = this.fileStorageLocation.resolve(relativePath).normalize();
        if (!resolved.startsWith(this.fileStorageLocation)
                || resolved.equals(this.fileStorageLocation)) {
            throw new FileStorageException("Invalid file path: " + relativePath);
        }
        return resolved;
    }
}
