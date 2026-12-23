package io.github.olgastarikova.ateliershop.controller;

import io.github.olgastarikova.ateliershop.dto.user.UserResponseDto;
import io.github.olgastarikova.ateliershop.mapper.UserMapper;
import io.github.olgastarikova.ateliershop.model.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Users", description = "Current user's account")
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final UserMapper userMapper;

    /** The principal is loaded by JwtAuthenticationFilter together with its roles. */
    @Operation(summary = "Get the current user")
    @GetMapping("/me")
    public UserResponseDto me(@AuthenticationPrincipal User user) {
        return userMapper.toDto(user);
    }
}
