package com.farmers2customers.catalog.dto;

import jakarta.validation.constraints.NotBlank;

public record CategoryInput(
        Long parentId,
        @NotBlank String name,
        String imageUrl,
        Integer sortOrder,
        Boolean active) {
}
