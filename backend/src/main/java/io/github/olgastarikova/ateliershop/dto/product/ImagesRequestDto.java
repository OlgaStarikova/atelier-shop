package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ImagesRequestDto(
        @Schema(description = "all photos of the product in display order, the main one first")
        @NotNull
        @Size(max = 20, message = "{validation.images-size}")
        List<@NotNull @Valid ImagePlaceDto> images
) {
}
