package com.eugene.sharednotes.sharing.exceptions;

public class ShareNotFoundException extends RuntimeException {
    public ShareNotFoundException() {
        super("Share not found");
    }
}
