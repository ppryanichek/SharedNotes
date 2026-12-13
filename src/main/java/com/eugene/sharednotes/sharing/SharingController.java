package com.eugene.sharednotes.sharing;

import com.eugene.sharednotes.security.JwtPrincipal;
import com.eugene.sharednotes.sharing.dto.ChangeSharingRoleRequest;
import com.eugene.sharednotes.sharing.dto.RecipientResponse;
import com.eugene.sharednotes.sharing.dto.ShareRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/notes/{noteId}/shares")
@RequiredArgsConstructor
public class SharingController {
    private final SharingService sharingService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecipientResponse shareWith(@AuthenticationPrincipal JwtPrincipal principal,
                                       @PathVariable Long noteId,
                                       @Valid @RequestBody ShareRequest request) {
        return sharingService.shareWith(principal.id(), noteId, request);
    }

    @GetMapping
    public List<RecipientResponse> findRecipientsOfNote(@AuthenticationPrincipal JwtPrincipal principal,
                                                        @PathVariable Long noteId) {
        return sharingService.findRecipientsOfNote(principal.id(), noteId);
    }

    @PutMapping("/{recipientId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeRole(@AuthenticationPrincipal JwtPrincipal principal,
                           @PathVariable Long noteId,
                           @PathVariable Long recipientId,
                           @Valid @RequestBody ChangeSharingRoleRequest request) {
        sharingService.changeRole(principal.id(), noteId, recipientId, request);
    }

    @DeleteMapping("/{recipientId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeAccess(@AuthenticationPrincipal JwtPrincipal principal,
                             @PathVariable Long noteId,
                             @PathVariable Long recipientId) {
        sharingService.revokeAccess(principal.id(), noteId, recipientId);
    }
}
