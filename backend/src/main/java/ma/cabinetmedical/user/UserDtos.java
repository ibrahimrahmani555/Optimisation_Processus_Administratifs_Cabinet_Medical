package ma.cabinetmedical.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class UserDtos {
    private UserDtos() {
    }

    public enum UserStatus {
        ALL,
        ACTIVE,
        INACTIVE
    }

    public record CreateUserRequest(
            @NotBlank(message = "Le prénom est obligatoire")
            @Size(max = 80, message = "Le prénom ne doit pas dépasser 80 caractères")
            String firstName,
            @NotBlank(message = "Le nom est obligatoire")
            @Size(max = 80, message = "Le nom ne doit pas dépasser 80 caractères")
            String lastName,
            @NotBlank(message = "L'adresse e-mail est obligatoire")
            @Email(message = "L'adresse e-mail n'est pas valide")
            @Size(max = 190, message = "L'adresse e-mail ne doit pas dépasser 190 caractères")
            String email,
            @NotBlank(message = "Le mot de passe initial est obligatoire")
            @Size(min = 12, max = 200, message = "Le mot de passe doit contenir entre 12 et 200 caractères")
            String password,
            @NotNull(message = "Le rôle est obligatoire")
            Role role,
            @NotNull(message = "Le cabinet est obligatoire")
            UUID cabinetId
    ) {
    }

    public record UpdateUserRequest(
            @NotBlank(message = "Le prénom est obligatoire")
            @Size(max = 80, message = "Le prénom ne doit pas dépasser 80 caractères")
            String firstName,
            @NotBlank(message = "Le nom est obligatoire")
            @Size(max = 80, message = "Le nom ne doit pas dépasser 80 caractères")
            String lastName,
            @NotBlank(message = "L'adresse e-mail est obligatoire")
            @Email(message = "L'adresse e-mail n'est pas valide")
            @Size(max = 190, message = "L'adresse e-mail ne doit pas dépasser 190 caractères")
            String email,
            @NotNull(message = "Le rôle est obligatoire")
            Role role,
            @NotNull(message = "Le cabinet est obligatoire")
            UUID cabinetId
    ) {
    }

    public record UpdateUserStatusRequest(
            @NotNull(message = "Le statut est obligatoire")
            Boolean active
    ) {
    }

    public record UserResponse(
            UUID id,
            String firstName,
            String lastName,
            String email,
            Role role,
            boolean active,
            Instant createdAt,
            Instant updatedAt,
            UUID cabinetId,
            String cabinetName,
            boolean cabinetActive
    ) {
        public static UserResponse from(User user) {
            return new UserResponse(
                    user.getId(),
                    user.getFirstName(),
                    user.getLastName(),
                    user.getEmail(),
                    user.getRole(),
                    user.isActive(),
                    user.getCreatedAt(),
                    user.getUpdatedAt(),
                    user.getCabinet().getId(),
                    user.getCabinet().getName(),
                    user.getCabinet().isActive()
            );
        }
    }

    public record UserPage(
            List<UserResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
    }
}
