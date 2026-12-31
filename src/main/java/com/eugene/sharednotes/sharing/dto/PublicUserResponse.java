package com.eugene.sharednotes.sharing.dto;

import com.eugene.sharednotes.user.UserEntity;

public record PublicUserResponse(Long id, String username) {
    public static PublicUserResponse from(UserEntity user) {
        return new PublicUserResponse(user.getId(), user.getUsername());
    }
}
