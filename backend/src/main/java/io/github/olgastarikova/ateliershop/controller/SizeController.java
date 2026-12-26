package io.github.olgastarikova.ateliershop.controller;

import io.github.olgastarikova.ateliershop.dto.size.SizeAdminDto;
import io.github.olgastarikova.ateliershop.dto.size.SizeDto;
import io.github.olgastarikova.ateliershop.dto.size.SizeRequestDto;
import io.github.olgastarikova.ateliershop.service.SizeService;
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

/** The list is public (SecurityConfig: GET /sizes), everything else needs the ADMIN role. */
@Tag(name = "Sizes", description = "Size dictionary: public list and admin editing")
@RestController
@RequestMapping("/sizes")
@RequiredArgsConstructor
public class SizeController {

    private final SizeService sizeService;

    @Operation(summary = "Get all sizes in display order")
    @SecurityRequirements
    @GetMapping
    public List<SizeDto> getAll() {
        return sizeService.getAll();
    }

    @Operation(summary = "Get a size for editing")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{id}/admin")
    public SizeAdminDto getForAdmin(@PathVariable Long id) {
        return sizeService.getForAdmin(id);
    }

    @Operation(summary = "Create a size", description = "409 if the code is taken.")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SizeAdminDto create(@Valid @RequestBody SizeRequestDto request) {
        return sizeService.create(request);
    }

    @Operation(summary = "Replace a size",
            description = "Every field is sent."
                    + " 409 if the code differs from the saved one: it cannot be changed.")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public SizeAdminDto update(@PathVariable Long id,
                              @Valid @RequestBody SizeRequestDto request) {
        return sizeService.update(id, request);
    }

    @Operation(summary = "Delete a size",
            description = "Its code becomes free. 409 if a product variant uses it.")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        sizeService.delete(id);
    }
}
