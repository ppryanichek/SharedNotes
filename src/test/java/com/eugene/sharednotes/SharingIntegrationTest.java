package com.eugene.sharednotes;

import com.eugene.sharednotes.error.dto.ErrorCode;
import com.eugene.sharednotes.note.dto.CreateNoteRequest;
import com.eugene.sharednotes.note.dto.NoteResponse;
import com.eugene.sharednotes.note.dto.UpdateNoteRequest;
import com.eugene.sharednotes.sharing.SharingRole;
import com.eugene.sharednotes.sharing.dto.ChangeSharingRoleRequest;
import com.eugene.sharednotes.sharing.dto.RecipientResponse;
import com.eugene.sharednotes.sharing.dto.ShareRequest;
import com.eugene.sharednotes.support.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SharingIntegrationTest extends IntegrationTestBase {

    private static final String OWNER_USERNAME = "Owner";
    private static final String RECIPIENT_USERNAME = "Recipient";
    private static final String OTHER_USERNAME = "OtherUser";
    private static final String MISSING_USERNAME = "MissingUsername";


    private String ownerToken;
    private String recipientToken;

    @BeforeEach
    void setUp() throws Exception {
        ownerToken = register(OWNER_USERNAME, "owner@mail.ru").accessToken();
        recipientToken = register(RECIPIENT_USERNAME, "recipient@mail.ru").accessToken();
    }

    private record SharedNote(NoteResponse note, Long recipientId) {
    }

    private SharedNote createSharedNote(SharingRole role) throws Exception {
        NoteResponse note = createNote("Title", "Body", ownerToken);
        Long recipientId = giveAccess(note.id(), RECIPIENT_USERNAME, role).user().id();
        return new SharedNote(note, recipientId);
    }

    private NoteResponse createNote(String title, String body, String token) throws Exception {
        ResultActions result = mockMvc
                .perform(post("/notes")
                        .with(bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new CreateNoteRequest(title, body))))
                .andExpect(status().isCreated());

        return bodyOf(result, NoteResponse.class);
    }

    private MockHttpServletRequestBuilder giveAccessRequest(Long noteId, String username, SharingRole role) {
        return post("/notes/{noteId}/shares", noteId)
                .with(bearer(ownerToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(new ShareRequest(username, role)));
    }

    private RecipientResponse giveAccess(Long noteId, String recipientUsername, SharingRole role) throws Exception {
        ResultActions result = mockMvc
                .perform(giveAccessRequest(noteId, recipientUsername, role))
                .andExpect(status().isCreated());
        return bodyOf(result, RecipientResponse.class);
    }

    private void changeRole(Long noteId, Long recipientId, SharingRole newRole) throws Exception {
        mockMvc.perform(put("/notes/{noteId}/shares/{recipientId}", noteId, recipientId)
                        .with(bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new ChangeSharingRoleRequest(newRole))))
                .andExpect(status().isNoContent());
    }

    private MockHttpServletRequestBuilder updateSharedNoteRequest(Long noteId, String token, String title, String body) {
        return patch("/shared-notes/{noteId}", noteId)
                .with(bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(new UpdateNoteRequest(title, body)));
    }

    private NoteResponse updateSharedNote(Long noteId, String token, String title, String body) throws Exception {
        ResultActions result = mockMvc.perform(updateSharedNoteRequest(noteId, token, title, body))
                .andExpect(status().isOk());
        return bodyOf(result, NoteResponse.class);
    }

    private void revokeAccess(Long noteId, Long recipientId) throws Exception {
        mockMvc.perform(delete("/notes/{noteId}/shares/{recipientId}", noteId, recipientId)
                        .with(bearer(ownerToken)))
                .andExpect(status().isNoContent());
    }

    @Test
    void shouldReturnSharedNote_whenSearchingByText() throws Exception {
        NoteResponse first = createNote("First", "Body", ownerToken);
        NoteResponse second = createNote("Second", "Body", ownerToken);

        giveAccess(first.id(), RECIPIENT_USERNAME, SharingRole.READER);
        giveAccess(second.id(), RECIPIENT_USERNAME, SharingRole.READER);

        mockMvc.perform(get("/shared-notes")
                        .with(bearer(recipientToken))
                        .param("text", "First"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].note.id").value(first.id()))
                .andExpect(jsonPath("$.content[0].note.title").value("First"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void shouldCompleteAccessLifecycle_fromGrantToRevoke() throws Exception {
        SharedNote shared = createSharedNote(SharingRole.READER);

        // получатель видит заметку и роль
        mockMvc.perform(get("/shared-notes")
                        .with(bearer(recipientToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].note.id").value(shared.note().id()))
                .andExpect(jsonPath("$.content[0].role").value(SharingRole.READER.name()));

        changeRole(shared.note().id(), shared.recipientId(), SharingRole.WRITER);

        NoteResponse updated = updateSharedNote(shared.note().id(), recipientToken, "NewTitle", "NewBody");
        assertThat(updated.title()).isEqualTo("NewTitle");
        assertThat(updated.body()).isEqualTo("NewBody");
        assertThat(updated.updatedAt()).isAfter(shared.note().updatedAt());

        mockMvc.perform(get("/notes/{noteId}", shared.note().id())
                        .with(bearer(ownerToken)))
                .andExpect(jsonPath("$.title").value("NewTitle"))
                .andExpect(jsonPath("$.body").value("NewBody"));

        // владелец видит получателя
        mockMvc.perform(get("/notes/{noteId}/shares", shared.note().id())
                        .with(bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].role").value(SharingRole.WRITER.name()));

        revokeAccess(shared.note().id(), shared.recipientId());

        // получатель не видит заметку и не может её править
        mockMvc.perform(get("/shared-notes")
                        .with(bearer(recipientToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.page.totalElements").value(0));

        mockMvc.perform(updateSharedNoteRequest(shared.note().id(), recipientToken, "NewTitle", "NewBody"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(ErrorCode.NOTE_NOT_FOUND.name()));
    }

    @Nested
    class SoftDeletedUsers {
        @Test
        void shouldSetDeletedTrue_whenRecipientIsSoftDeleted() throws Exception {
            SharedNote shared = createSharedNote(SharingRole.READER);

            mockMvc.perform(delete("/users/me").with(bearer(recipientToken)))
                    .andExpect(status().isNoContent());

            mockMvc.perform(get("/notes/{noteId}/shares", shared.note().id())
                            .with(bearer(ownerToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].user.id").value(shared.recipientId()))
                    .andExpect(jsonPath("$[0].deleted").value(true));

            revokeAccess(shared.note().id(), shared.recipientId());

            mockMvc.perform(get("/notes/{noteId}/shares", shared.note().id())
                            .with(bearer(ownerToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        void shouldHideNotesFromRecipient_whenOwnerIsSoftDeleted() throws Exception {
            SharedNote shared = createSharedNote(SharingRole.READER);

            mockMvc.perform(get("/shared-notes")
                            .with(bearer(recipientToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].note.id").value(shared.note().id()))
                    .andExpect(jsonPath("$.content[0].role").value(SharingRole.READER.name()));

            mockMvc.perform(delete("/users/me").with(bearer(ownerToken)))
                    .andExpect(status().isNoContent());

            mockMvc.perform(get("/shared-notes")
                            .with(bearer(recipientToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").isEmpty())
                    .andExpect(jsonPath("$.page.totalElements").value(0));

            mockMvc.perform(updateSharedNoteRequest(shared.note().id(), recipientToken, "NewTitle", "NewBody"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(ErrorCode.NOTE_NOT_FOUND.name()));
        }
    }

    @Nested
    class Permissions {
        private String otherToken;

        @BeforeEach
        void setUp() throws Exception {
            otherToken = register(OTHER_USERNAME, "other@mail.ru").accessToken();
        }

        @Test
        void shouldReturn403_whenReaderTriesToUpdateNote() throws Exception {
            SharedNote shared = createSharedNote(SharingRole.READER);

            mockMvc.perform(updateSharedNoteRequest(shared.note().id(), recipientToken, "NewTitle", "NewBody"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(ErrorCode.INSUFFICIENT_PERMISSION.name()));

            mockMvc.perform(get("/notes/{noteId}", shared.note().id())
                            .with(bearer(ownerToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("Title"))
                    .andExpect(jsonPath("$.body").value("Body"));
        }

        @Test
        void shouldReturn404_whenUserWithoutAccessTriesToUpdateNote() throws Exception {
            SharedNote shared = createSharedNote(SharingRole.READER);

            mockMvc.perform(updateSharedNoteRequest(shared.note().id(), otherToken, "NewTitle", "NewBody"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(ErrorCode.NOTE_NOT_FOUND.name()));
        }

        @Test
        void shouldReturnEmptyNotePage_whenUserWithoutAccessRequestsSharedNotes() throws Exception {
            createSharedNote(SharingRole.READER);

            mockMvc.perform(get("/shared-notes")
                            .with(bearer(otherToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").isEmpty())
                    .andExpect(jsonPath("$.page.totalElements").value(0));
        }

        @Test
        void shouldReturn404_whenNonOwnerChangesRole() throws Exception {
            SharedNote shared = createSharedNote(SharingRole.WRITER);

            mockMvc.perform(put("/notes/{noteId}/shares/{recipientId}", shared.note().id(), shared.recipientId())
                            .with(bearer(recipientToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(new ChangeSharingRoleRequest(SharingRole.READER))))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(ErrorCode.NOTE_NOT_FOUND.name()));

            mockMvc.perform(get("/notes/{noteId}/shares", shared.note().id())
                            .with(bearer(ownerToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].role").value(SharingRole.WRITER.name()));
        }

        @Test
        void shouldReturn404_whenNonOwnerGiveAccess() throws Exception {
            NoteResponse note = createNote("Title", "Body", ownerToken);

            mockMvc.perform(post("/notes/{noteId}/shares", note.id())
                            .with(bearer(recipientToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(new ShareRequest(OTHER_USERNAME, SharingRole.READER))))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(ErrorCode.NOTE_NOT_FOUND.name()));
        }
    }

    @Nested
    class AccessErrors {
        @Test
        void shouldReturn409_whenAccessDuplicates() throws Exception {
            SharedNote shared = createSharedNote(SharingRole.READER);

            mockMvc.perform(giveAccessRequest(shared.note().id(), RECIPIENT_USERNAME, SharingRole.READER))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(ErrorCode.DUPLICATE_SHARE.name()));
        }

        @Test
        void shouldReturn400_whenOwnerSelfShare() throws Exception {
            NoteResponse note = createNote("Title", "Body", ownerToken);

            mockMvc.perform(giveAccessRequest(note.id(), OWNER_USERNAME, SharingRole.WRITER))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(ErrorCode.SELF_SHARE.name()));
        }

        @Test
        void shouldReturn404_whenRecipientDoesNotExist() throws Exception {
            NoteResponse note = createNote("Title", "Body", ownerToken);

            mockMvc.perform(giveAccessRequest(note.id(), MISSING_USERNAME, SharingRole.READER))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(ErrorCode.USER_NOT_FOUND.name()));
        }
    }

    @Nested
    class Authentication {
        @Test
        void shouldReturn401_whenGivingAccessWithoutToken() throws Exception {
            NoteResponse note = createNote("Title", "Body", ownerToken);

            mockMvc.perform(post("/notes/{noteId}/shares", note.id())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jsonMapper.writeValueAsString(new ShareRequest(RECIPIENT_USERNAME, SharingRole.READER))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(ErrorCode.UNAUTHORIZED.name()));
        }

        @Test
        void shouldReturn401_whenRequestingSharedNotesWithoutToken() throws Exception {
            mockMvc.perform(get("/shared-notes"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(ErrorCode.UNAUTHORIZED.name()));
        }
    }
}
