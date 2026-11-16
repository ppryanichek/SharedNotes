package com.eugene.sharednotes.sharing.exceptions;

public class SelfShareException extends RuntimeException {
    public SelfShareException() {
        super("Cannot share a note with yourself");
    }
}
