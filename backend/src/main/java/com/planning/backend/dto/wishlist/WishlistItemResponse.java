package com.planning.backend.dto.wishlist;

import java.time.Instant;

import com.planning.backend.dto.ImageSize;
import com.planning.backend.dto.user.UserResponse;
import com.planning.backend.entity.WishlistItem;

public record WishlistItemResponse(
        Long id,
        String title,
        String description,
        String imageUrl,
        ImageSize imageSize, // null — розміри невідомі
        UserResponse owner,
        Instant createdAt,
        boolean fulfilled,
        Instant fulfilledAt) {

    public static WishlistItemResponse from(WishlistItem item, ImageSize imageSize) {
        return new WishlistItemResponse(item.getId(), item.getTitle(), item.getDescription(), item.getImageUrl(), imageSize,
                UserResponse.from(item.getOwner()), item.getCreatedAt(), item.isFulfilled(), item.getFulfilledAt());
    }
}
