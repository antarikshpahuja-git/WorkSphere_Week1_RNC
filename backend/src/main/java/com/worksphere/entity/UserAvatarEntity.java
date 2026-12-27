package com.worksphere.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Stores processed, bounded user profile avatar image bytes in a dedicated table
 * decoupled from UserEntity so ordinary user/auth/task queries never fetch BYTEA blobs.
 */
@Entity
@Table(name = "user_avatars")
public class UserAvatarEntity {

    @Id
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "content_type", nullable = false, length = 30)
    private String contentType;

    @Column(name = "byte_size", nullable = false)
    private int byteSize;

    @Column(name = "data", nullable = false, columnDefinition = "bytea")
    private byte[] data;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public UserAvatarEntity() {
    }

    public UserAvatarEntity(Long userId, String contentType, byte[] data) {
        this.userId = userId;
        this.contentType = contentType;
        this.data = data;
        this.byteSize = data != null ? data.length : 0;
    }

    @PrePersist
    void onCreate() {
        syncSizeAndTimestamp();
    }

    @PreUpdate
    void onUpdate() {
        syncSizeAndTimestamp();
    }

    private void syncSizeAndTimestamp() {
        this.byteSize = data != null ? data.length : 0;
        this.updatedAt = Instant.now();
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public int getByteSize() {
        return byteSize;
    }

    public byte[] getData() {
        return data;
    }

    public void setData(byte[] data) {
        this.data = data;
        this.byteSize = data != null ? data.length : 0;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
