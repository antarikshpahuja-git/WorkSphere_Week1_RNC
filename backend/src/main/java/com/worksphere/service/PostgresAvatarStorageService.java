package com.worksphere.service;

import com.worksphere.entity.UserAvatarEntity;
import com.worksphere.repository.UserAvatarRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Optional;

/**
 * PostgreSQL-backed avatar storage implementation using the dedicated user_avatars table.
 * Never touches the container filesystem (safe for ephemeral Render Free deployments).
 */
@Service
@Profile("!test")
public class PostgresAvatarStorageService implements AvatarStorageService {

    private final UserAvatarRepository userAvatarRepository;

    public PostgresAvatarStorageService(UserAvatarRepository userAvatarRepository) {
        this.userAvatarRepository = Objects.requireNonNull(
                userAvatarRepository,
                "userAvatarRepository must not be null"
        );
    }

    @Override
    @Transactional
    public StoredAvatar store(Long userId, String contentType, byte[] data) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(contentType, "contentType must not be null");
        Objects.requireNonNull(data, "data must not be null");

        UserAvatarEntity entity = userAvatarRepository.findById(userId)
                .orElseGet(() -> new UserAvatarEntity(userId, contentType, data));
        entity.setContentType(contentType);
        entity.setData(data);

        UserAvatarEntity saved = userAvatarRepository.saveAndFlush(entity);
        return toStoredAvatar(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StoredAvatar> findByUserId(Long userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return userAvatarRepository.findById(userId).map(PostgresAvatarStorageService::toStoredAvatar);
    }

    @Override
    @Transactional
    public void deleteByUserId(Long userId) {
        if (userId == null) {
            return;
        }
        userAvatarRepository.deleteById(userId);
    }

    private static StoredAvatar toStoredAvatar(UserAvatarEntity entity) {
        return new StoredAvatar(
                entity.getUserId(),
                entity.getContentType(),
                entity.getByteSize(),
                entity.getData(),
                entity.getUpdatedAt()
        );
    }
}
