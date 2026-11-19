package studio.gavrilova.shop.security;

import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import studio.gavrilova.shop.dto.user.UserLoginRequestDto;
import studio.gavrilova.shop.dto.user.UserLoginResponseDto;

@Service
@RequiredArgsConstructor
public class AuthenticationService {

    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;

    /** Throws BadCredentialsException (401) for an unknown email or a wrong password. */
    public UserLoginResponseDto authenticate(UserLoginRequestDto request) {
        String email = request.email(); // already normalized by the DTO
        authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(email, request.password()));
        return new UserLoginResponseDto(jwtUtil.generateToken(email));
    }
}
