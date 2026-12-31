package com.eugene.sharednotes.sharing;

public interface RecipientProjection {
    Long getUserId();
    String getUsername();
    SharingRole getRole();
    boolean getDeleted();
}
