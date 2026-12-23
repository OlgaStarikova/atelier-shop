package io.github.olgastarikova.ateliershop.controller;

import io.github.olgastarikova.ateliershop.dto.user.UserLoginRequestDto;
import io.github.olgastarikova.ateliershop.dto.user.UserLoginResponseDto;
import io.github.olgastarikova.ateliershop.dto.user.UserRegistrationRequestDto;
import io.github.olgastarikova.ateliershop.dto.user.UserResponseDto;
import io.github.olgastarikova.ateliershop.security.AuthenticationService;
import io.github.olgastarikova.ateliershop.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Authentication", description = "Registration and login (public)")
@SecurityRequirements // public: no lock icon in Swagger
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthenticationController {

    private final UserService userService;
    private final AuthenticationService authenticationService;

    @Operation(summary = "Register a customer",
            description = "Creates a user with the USER role. 409 if the email is taken.")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponseDto register(@Valid @RequestBody UserRegistrationRequestDto request) {
        return userService.register(request);
    }

    @Operation(summary = "Log in",
            description = "Returns a JWT for the Authorization: Bearer header.")
    @PostMapping("/login")
    public UserLoginResponseDto login(@Valid @RequestBody UserLoginRequestDto request) {
        return authenticationService.authenticate(request);
    }
}
