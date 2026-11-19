package studio.gavrilova.shop.dto.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import studio.gavrilova.shop.util.EmailNormalizer;
import studio.gavrilova.shop.validation.FieldMatch;

@FieldMatch(first = "password", second = "repeatPassword", message = "passwords do not match")
public record UserRegistrationRequestDto(
        @NotBlank @Email @Size(max = 254)
        String email,

        // bcrypt ignores everything after 72 bytes
        @NotBlank @Size(min = 8, max = 72)
        String password,

        @NotBlank
        String repeatPassword,

        @NotBlank @Size(max = 50)
        String firstName,

        @NotBlank @Size(max = 50)
        String lastName
) {

    /** Runs before validation, so " Anna@Example.com " is accepted and stored lowercased. */
    public UserRegistrationRequestDto {
        email = email == null ? null : EmailNormalizer.normalize(email);
    }
}
