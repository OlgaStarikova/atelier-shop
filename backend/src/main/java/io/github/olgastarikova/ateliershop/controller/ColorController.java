package io.github.olgastarikova.ateliershop.controller;

import io.github.olgastarikova.ateliershop.dto.color.ColorAdminDto;
import io.github.olgastarikova.ateliershop.dto.color.ColorDto;
import io.github.olgastarikova.ateliershop.dto.color.ColorRequestDto;
import io.github.olgastarikova.ateliershop.i18n.Localized;
import io.github.olgastarikova.ateliershop.service.ColorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The list is public (SecurityConfig: GET /colors), everything else needs the ADMIN role. */
@Tag(name = "Colors", description = "Color dictionary: public list and admin editing")
@RestController
@RequestMapping("/colors")
@RequiredArgsConstructor
public class ColorController {

    private final ColorService colorService;

    @Operation(summary = "Get all colors in display order")
    @SecurityRequirements
    @Localized
    @GetMapping
    public List<ColorDto> getAll() {
        return colorService.getAll();
    }

    @Operation(summary = "Get a color for editing")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{id}/admin")
    public ColorAdminDto getForAdmin(@PathVariable Long id) {
        return colorService.getForAdmin(id);
    }

    @Operation(summary = "Create a color", description = "409 if the code is taken.")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ColorAdminDto create(@Valid @RequestBody ColorRequestDto request) {
        return colorService.create(request);
    }

    @Operation(summary = "Replace a color",
            description = "Every field is sent. Translations not in the request are removed."
                    + " 409 if the code differs from the saved one: it cannot be changed.")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public ColorAdminDto update(@PathVariable Long id,
                              @Valid @RequestBody ColorRequestDto request) {
        return colorService.update(id, request);
    }

    @Operation(summary = "Delete a color",
            description = "Its code becomes free. 409 if a product variant or photo uses it.")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        colorService.delete(id);
    }
}
