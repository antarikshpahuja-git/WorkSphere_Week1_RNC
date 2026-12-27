package com.worksphere.service;

import java.time.Instant;
import java.util.Optional;

/**
 * Storage abstraction for processed user avatar images.
 * Allows future migration from PostgreSQL BYTEA storage to object storage (e.g., S3/R2)
 * without coupling controllers or image processing logic to the backing store.
 */
public interface AvatarStorageService {

    StoredAvatar store(Long userId, String contentType, byte[] data);

    Optional<StoredAvatar> findByUserId(Long userId);

    void deleteByUserId(Long userId);

    record StoredAvatar(Long userId, String contentType, int byteSize, byte[] data, Instant updatedAt) {
    }
}
