package io.github.olgastarikova.ateliershop.mapper;

import io.github.olgastarikova.ateliershop.config.MapperConfig;
import io.github.olgastarikova.ateliershop.dto.user.UserResponseDto;
import io.github.olgastarikova.ateliershop.model.Role;
import io.github.olgastarikova.ateliershop.model.User;
import java.util.Set;
import java.util.stream.Collectors;
import org.mapstruct.Mapper;

@Mapper(config = MapperConfig.class)
public interface UserMapper {

    UserResponseDto toDto(User user);

    /** Roles as plain names for the client: ["USER", "ADMIN"]. */
    default Set<String> toRoleNames(Set<Role> roles) {
        return roles.stream()
                .map(role -> role.getName().name())
                .collect(Collectors.toSet());
    }
}
