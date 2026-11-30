package com.farmers2customers.catalog.dto;

import java.util.List;

import com.farmers2customers.catalog.entity.Category;

public record CategoryDto(
        Long id,
        Long parentId,
        String name,
        String slug,
        String imageUrl,
        int sortOrder,
        boolean active,
        List<CategoryDto> children) {

    public static CategoryDto from(Category c, List<CategoryDto> children) {
        return new CategoryDto(c.getId(), c.getParentId(), c.getName(), c.getSlug(),
                c.getImageUrl(), c.getSortOrder(), c.isActive(), children);
    }
}
