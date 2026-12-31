package com.eugene.sharednotes.sharing.exceptions;

public class SharePermissionDeniedException extends RuntimeException {
    public SharePermissionDeniedException() {
        super("Insufficient access permission");
    }
}
