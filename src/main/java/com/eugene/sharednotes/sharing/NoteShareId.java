package com.eugene.sharednotes.sharing;

import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Objects;

@NoArgsConstructor
@AllArgsConstructor
@Embeddable
public class NoteShareId implements Serializable {
    private Long noteId;
    private Long userId;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof NoteShareId n)) return false;
        return Objects.equals(noteId, n.noteId) && Objects.equals(userId, n.userId);
    }

    @Override
    public int hashCode() {
       return Objects.hash(noteId, userId);
    }
}
