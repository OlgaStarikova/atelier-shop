package io.github.olgastarikova.ateliershop.dto.user;

import io.github.olgastarikova.ateliershop.util.EmailNormalizer;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

// no password length rules here: a wrong password is simply 401, not a hint about the policy
public record UserLoginRequestDto(
        @NotBlank @Email
        String email,

        @NotBlank
        String password
) {

    public UserLoginRequestDto {
        email = email == null ? null : EmailNormalizer.normalize(email);
    }
}
