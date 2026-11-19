package studio.gavrilova.shop.service.impl;

import java.util.Arrays;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import studio.gavrilova.shop.dto.user.UserRegistrationRequestDto;
import studio.gavrilova.shop.dto.user.UserResponseDto;
import studio.gavrilova.shop.exception.RegistrationException;
import studio.gavrilova.shop.mapper.UserMapper;
import studio.gavrilova.shop.model.Role.RoleName;
import studio.gavrilova.shop.model.User;
import studio.gavrilova.shop.repository.RoleRepository;
import studio.gavrilova.shop.repository.UserRepository;
import studio.gavrilova.shop.service.UserService;
import studio.gavrilova.shop.util.EmailNormalizer;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;

    @Override
    @Transactional
    public UserResponseDto register(UserRegistrationRequestDto request) {
        String email = request.email(); // already normalized by the DTO
        if (userRepository.existsByEmail(email)) {
            throw new RegistrationException("A user with this email is already registered");
        }
        User user = newUser(email, request.password(), request.firstName(), request.lastName(),
                RoleName.USER);
        try {
            return userMapper.toDto(userRepository.save(user));
        } catch (DataIntegrityViolationException e) {
            // two registrations with the same email at the same moment: ux_users_email wins
            throw new RegistrationException("A user with this email is already registered");
        }
    }

    @Override
    @Transactional
    public void createAdminIfMissing(String email, String password) {
        String normalized = EmailNormalizer.normalize(email);
        if (userRepository.existsByEmail(normalized)) {
            return;
        }
        userRepository.save(newUser(normalized, password, "Admin", "Admin",
                RoleName.USER, RoleName.ADMIN));
        log.info("Admin account created");
    }

    private User newUser(String email, String rawPassword, String firstName, String lastName,
                         RoleName... roles) {
        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setRoles(Arrays.stream(roles)
                .map(name -> roleRepository.findByName(name).orElseThrow(
                        () -> new IllegalStateException("Role " + name + " is missing in the DB")))
                .collect(Collectors.toSet()));
        return user;
    }
}
