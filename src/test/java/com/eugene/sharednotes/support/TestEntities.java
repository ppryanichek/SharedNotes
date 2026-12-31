package com.eugene.sharednotes.support;

import com.eugene.sharednotes.common.Role;
import com.eugene.sharednotes.note.NoteEntity;
import com.eugene.sharednotes.user.UserEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;

public final class TestEntities {
    private TestEntities() {}

    public static UserEntity user(String username, String email) {
        return user(username, email, null);
    }

    public static UserEntity user(String username, String email, Instant deletedAt) {
        return user(null, username, email, deletedAt);
    }

    public static UserEntity user(Long id, String username, String email, Instant deletedAt) {
        return UserEntity.builder()
                .id(id)
                .username(username)
                .email(email)
                .password("hashed")
                .role(Role.USER)
                .deletedAt(deletedAt)
                .build();
    }


    public static NoteEntity note(Long id, String title, String body, UserEntity owner) {
        NoteEntity note = note(title, body, owner);
        ReflectionTestUtils.setField(note, "id", id);
        return note;
    }

    public static NoteEntity note(String title, String body, UserEntity owner) {
        return NoteEntity.builder()
                .title(title)
                .body(body)
                .owner(owner)
                .build();
    }
}
