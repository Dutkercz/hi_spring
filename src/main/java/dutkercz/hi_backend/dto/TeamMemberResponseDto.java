package dutkercz.hi_backend.dto;

import dutkercz.hi_backend.model.User;
import dutkercz.hi_backend.model.enums.UserRole;

import java.time.LocalDateTime;

public record TeamMemberResponseDto(
        Long id,
        String fullName,
        String email,
        UserRole role,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        boolean hasPhoto
) {
    public TeamMemberResponseDto(User user) {
        this(user.getId(), user.getFullName(), user.getEmail(), user.getRole(), user.isEnabled(),
             user.getCreatedAt(), user.getUpdateAt(), user.getFileName() != null);
    }
}
