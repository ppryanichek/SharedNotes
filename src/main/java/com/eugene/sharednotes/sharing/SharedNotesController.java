package com.eugene.sharednotes.sharing;

import com.eugene.sharednotes.note.dto.NoteResponse;
import com.eugene.sharednotes.note.dto.UpdateNoteRequest;
import com.eugene.sharednotes.security.JwtPrincipal;
import com.eugene.sharednotes.sharing.dto.SharedNoteResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/shared-notes")
@RequiredArgsConstructor
public class SharedNotesController {
    private final SharingService sharingService;

    @GetMapping
    public Page<SharedNoteResponse> findSharedWithMe(@AuthenticationPrincipal JwtPrincipal principal,
                                                     @RequestParam(required = false) String text,
                                                     @PageableDefault(size = 20, sort = "note.updatedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return sharingService.findSharedWithMe(principal.id(), text, pageable);
    }

    @PatchMapping("/{noteId}")
    public NoteResponse updateSharedNote(@AuthenticationPrincipal JwtPrincipal principal,
                                         @PathVariable Long noteId,
                                         @Valid @RequestBody UpdateNoteRequest request) {
        return sharingService.updateSharedNote(principal.id(), noteId, request);
    }
}
