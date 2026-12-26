package io.github.olgastarikova.ateliershop.controller;

import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductLinkRequestDto;
import io.github.olgastarikova.ateliershop.service.ProductGroupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Writing only: linked products are read with a product (otherFabrics, ProductController). */
@Tag(name = "Product groups", description = "The same model in other fabrics, admin editing")
@RestController
@RequestMapping("/products/{id}/group")
@RequiredArgsConstructor
public class ProductGroupController {

    private final ProductGroupService groupService;

    @Operation(summary = "Link a product to the same model in another fabric",
            description = "Everything already linked to either product is linked too. 400 for an"
                    + " unknown productId or the product itself, 409 if the products are in"
                    + " different groups: remove one of them from its group first.")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ProductAdminDto link(@PathVariable Long id,
                                @Valid @RequestBody ProductLinkRequestDto request) {
        return groupService.link(id, request.productId());
    }

    @Operation(summary = "Remove a product from its group",
            description = "The rest stay linked to each other. 404 if it is not linked.")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@PathVariable Long id) {
        groupService.unlink(id);
    }
}
