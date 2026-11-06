package com.eugene.sharednotes.support;

import com.eugene.sharednotes.common.Role;
import com.eugene.sharednotes.note.NoteEntity;
import com.eugene.sharednotes.user.UserEntity;

import java.time.Instant;

public final class TestEntities {
    private TestEntities() {}

    public static UserEntity user(String username, String email) {
        return user(username, email, null);
    }

    public static UserEntity user(String username, String email, Instant deletedAt) {
        return UserEntity.builder()
                .username(username)
                .email(email)
                .password("hashed")
                .role(Role.USER)
                .deletedAt(deletedAt)
                .build();
    }

    public static NoteEntity note(String title, String body, UserEntity owner) {
        return NoteEntity.builder()
                .title(title)
                .body(body)
                .owner(owner)
                .build();
    }
}
