package com.eugene.sharednotes.sharing.dto;

import com.eugene.sharednotes.note.dto.NoteResponse;
import com.eugene.sharednotes.sharing.NoteShare;
import com.eugene.sharednotes.sharing.SharingRole;

public record SharedNoteResponse(NoteResponse note, PublicUserResponse owner, SharingRole role) {
    public static SharedNoteResponse from(NoteShare share) {
        NoteResponse note = NoteResponse.from(share.getNote());
        PublicUserResponse owner = PublicUserResponse.from(share.getNote().getOwner());
        return new SharedNoteResponse(note, owner, share.getRole());
    }
}
