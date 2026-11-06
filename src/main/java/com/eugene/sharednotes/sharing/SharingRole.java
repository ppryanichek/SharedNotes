package com.eugene.sharednotes.sharing;

import java.util.EnumSet;

import static com.eugene.sharednotes.sharing.SharingPermission.READ;
import static com.eugene.sharednotes.sharing.SharingPermission.WRITE;

public enum SharingRole {
    READER(EnumSet.of(READ)),
    WRITER(EnumSet.of(READ, WRITE));

    private final EnumSet<SharingPermission> permissions;

    SharingRole(EnumSet<SharingPermission> permissions) {
        this.permissions = permissions;
    }

    public boolean hasPermission(SharingPermission permission) {
        return this.permissions.contains(permission);
    }
}
