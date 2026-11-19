package studio.gavrilova.shop.dto.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import studio.gavrilova.shop.util.EmailNormalizer;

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
