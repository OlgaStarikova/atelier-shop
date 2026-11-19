package studio.gavrilova.shop.service;

import studio.gavrilova.shop.dto.user.UserRegistrationRequestDto;
import studio.gavrilova.shop.dto.user.UserResponseDto;

public interface UserService {

    /** Registers a customer with the USER role; 409 if the email is taken. */
    UserResponseDto register(UserRegistrationRequestDto request);

    /** Creates the admin (USER + ADMIN) if no user with this email exists yet. */
    void createAdminIfMissing(String email, String password);
}
