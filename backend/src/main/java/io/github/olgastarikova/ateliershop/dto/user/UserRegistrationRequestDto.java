package io.github.olgastarikova.ateliershop.dto.user;

import io.github.olgastarikova.ateliershop.util.EmailNormalizer;
import io.github.olgastarikova.ateliershop.validation.FieldMatch;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@FieldMatch(first = "password", second = "repeatPassword",
        message = "{validation.passwords-mismatch}")
public record UserRegistrationRequestDto(
        @NotBlank @Email @Size(max = 254)
        String email,

        // bcrypt ignores everything after 72 bytes
        @NotBlank @Size(min = 8, max = 72, message = "{validation.password-size}")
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
