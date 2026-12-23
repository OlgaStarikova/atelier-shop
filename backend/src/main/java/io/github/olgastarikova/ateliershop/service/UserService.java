package io.github.olgastarikova.ateliershop.service;

import io.github.olgastarikova.ateliershop.dto.user.UserRegistrationRequestDto;
import io.github.olgastarikova.ateliershop.dto.user.UserResponseDto;

public interface UserService {

    /** Registers a customer with the USER role; 409 if the email is taken. */
    UserResponseDto register(UserRegistrationRequestDto request);

    /** Creates the admin (USER + ADMIN) if no user with this email exists yet. */
    void createAdminIfMissing(String email, String password);
}
