package com.eugene.sharednotes.sharing.dto;

import com.eugene.sharednotes.sharing.SharingRole;
import jakarta.validation.constraints.NotNull;

public record ChangeSharingRoleRequest(@NotNull SharingRole newRole) {}
