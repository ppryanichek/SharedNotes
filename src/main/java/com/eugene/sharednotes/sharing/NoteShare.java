package com.eugene.sharednotes.sharing;

import com.eugene.sharednotes.note.NoteEntity;
import com.eugene.sharednotes.user.UserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Entity
@Table(name = "note_shares")
public class NoteShare {

    @EmbeddedId
    private NoteShareId id;

    @MapsId("noteId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "note_id", nullable = false)
    private NoteEntity note;

    @MapsId("userId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity recipient;

    @Setter
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SharingRole role;

    @Builder
    public NoteShare(NoteEntity note, UserEntity recipient, SharingRole role) {
        this.id = new NoteShareId();
        this.note = note;
        this.recipient = recipient;
        this.role = role;
    }
}
