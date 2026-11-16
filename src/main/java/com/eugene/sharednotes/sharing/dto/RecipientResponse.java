package com.eugene.sharednotes.sharing.dto;

import com.eugene.sharednotes.sharing.NoteShare;
import com.eugene.sharednotes.sharing.RecipientProjection;
import com.eugene.sharednotes.sharing.SharingRole;

public record RecipientResponse(
        PublicUserResponse user,
        SharingRole role,
        boolean deleted
) {
    public static RecipientResponse from(RecipientProjection projection) {
        PublicUserResponse user = new PublicUserResponse(projection.getUserId(), projection.getUsername());
        return new RecipientResponse(
                user,
                projection.getRole(),
                projection.getDeleted());
    }

    public static RecipientResponse from(NoteShare share) {
        PublicUserResponse user = PublicUserResponse.from(share.getRecipient());
        return new RecipientResponse(
                user,
                share.getRole(),
                share.getRecipient().getDeletedAt() != null);
    }
}
