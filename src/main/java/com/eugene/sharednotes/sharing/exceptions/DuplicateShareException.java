package com.eugene.sharednotes.sharing.exceptions;

public class DuplicateShareException extends RuntimeException {
    private static final String MESSAGE = "Note cannot be shared with user twice";

    public DuplicateShareException() {
        super(MESSAGE);
    }

    public DuplicateShareException(Throwable cause) {
        super(MESSAGE, cause);
    }
}
