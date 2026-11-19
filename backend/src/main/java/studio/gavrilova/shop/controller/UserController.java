package studio.gavrilova.shop.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import studio.gavrilova.shop.dto.user.UserResponseDto;
import studio.gavrilova.shop.mapper.UserMapper;
import studio.gavrilova.shop.model.User;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final UserMapper userMapper;

    /** The principal is loaded by JwtAuthenticationFilter together with its roles. */
    @GetMapping("/me")
    public UserResponseDto me(@AuthenticationPrincipal User user) {
        return userMapper.toDto(user);
    }
}
