package dutkercz.hi_backend.dto;

import dutkercz.hi_backend.model.enums.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TeamMemberUpdateDto(
        @NotBlank(message = "Informe o nome completo")
        @Size(max = 255, message = "O nome deve ter até 255 caracteres")
        String fullName,
        @NotBlank(message = "Informe o e-mail")
        @Email(message = "Informe um endereço de e-mail válido")
        @Size(max = 255, message = "O e-mail deve ter até 255 caracteres")
        String email,
        @NotNull(message = "Informe o nível de acesso")
        UserRole role,
        @NotNull(message = "Informe a situação da conta")
        Boolean active
) {}
