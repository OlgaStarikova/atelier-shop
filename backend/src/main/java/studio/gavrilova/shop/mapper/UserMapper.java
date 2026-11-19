package studio.gavrilova.shop.mapper;

import java.util.Set;
import java.util.stream.Collectors;
import org.mapstruct.Mapper;
import studio.gavrilova.shop.config.MapperConfig;
import studio.gavrilova.shop.dto.user.UserResponseDto;
import studio.gavrilova.shop.model.Role;
import studio.gavrilova.shop.model.User;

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
