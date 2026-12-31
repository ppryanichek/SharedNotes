package com.eugene.sharednotes.sharing.dto;

import com.eugene.sharednotes.sharing.SharingRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ShareRequest(
        @NotBlank String recipientUsername,
        @NotNull SharingRole role
) {}
