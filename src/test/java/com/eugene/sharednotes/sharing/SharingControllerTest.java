package com.eugene.sharednotes.sharing;

import com.eugene.sharednotes.common.Role;
import com.eugene.sharednotes.error.dto.ErrorCode;
import com.eugene.sharednotes.sharing.dto.ChangeSharingRoleRequest;
import com.eugene.sharednotes.sharing.dto.PublicUserResponse;
import com.eugene.sharednotes.sharing.dto.RecipientResponse;
import com.eugene.sharednotes.sharing.dto.ShareRequest;
import com.eugene.sharednotes.sharing.exceptions.DuplicateShareException;
import com.eugene.sharednotes.sharing.exceptions.ShareNotFoundException;
import com.eugene.sharednotes.support.ControllerTestBase;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


@WebMvcTest(SharingController.class)
class SharingControllerTest extends ControllerTestBase {
    private static final Long OWNER_ID = 1L;
    private static final Long RECIPIENT_ID = 2L;
    private static final String RECIPIENT_USERNAME = "Recipient";
    private static final Long NOTE_ID = 3L;

    private static final RequestPostProcessor AUTH_USER = authAs(OWNER_ID, Role.USER);

    @MockitoBean
    private SharingService sharingService;

    private static RecipientResponse recipientResponse(Long id, String username, boolean deleted) {
        return new RecipientResponse(
                new PublicUserResponse(id, username),
                SharingRole.READER,
                deleted);
    }

    @Nested
    class ShareWith {


        private MockHttpServletRequestBuilder shareWithRequest(Long noteId,
                                                               String recipientUsername,
                                                               SharingRole role) {
            return post("/notes/{noteId}/shares", noteId).with(AUTH_USER)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonMapper.writeValueAsString(new ShareRequest(recipientUsername, role)));
        }

        @Test
        void shouldReturn201_whenRequestIsValid() throws Exception {
            when(sharingService.shareWith(eq(OWNER_ID), eq(NOTE_ID), any(ShareRequest.class)))
                    .thenReturn(recipientResponse(RECIPIENT_ID, RECIPIENT_USERNAME, false));

            mockMvc.perform(shareWithRequest(NOTE_ID, RECIPIENT_USERNAME, SharingRole.READER))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.user.id").value(RECIPIENT_ID.intValue()))
                    .andExpect(jsonPath("$.user.username").value(RECIPIENT_USERNAME))
                    .andExpect(jsonPath("$.role").value(SharingRole.READER.name()))
                    .andExpect(jsonPath("$.deleted").value(false));

            verify(sharingService)
                    .shareWith(OWNER_ID, NOTE_ID, new ShareRequest(RECIPIENT_USERNAME, SharingRole.READER));
        }

        @Test
        void shouldReturn400_whenRecipientUsernameIsBlank() throws Exception {
            mockMvc.perform(shareWithRequest(NOTE_ID, "", SharingRole.READER))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(ErrorCode.VALIDATION_FAILED.name()));

            verifyNoInteractions(sharingService);
        }

        @Test
        void shouldReturn400_whenRoleIsMissing() throws Exception {
            mockMvc.perform(shareWithRequest(NOTE_ID, RECIPIENT_USERNAME, null))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(ErrorCode.VALIDATION_FAILED.name()));

            verifyNoInteractions(sharingService);
        }

        @Test
        void shouldReturn409_whenShareDuplicates() throws Exception {
            when(sharingService.shareWith(eq(OWNER_ID), eq(NOTE_ID), any(ShareRequest.class)))
                    .thenThrow(new DuplicateShareException());

            mockMvc.perform(shareWithRequest(NOTE_ID, RECIPIENT_USERNAME, SharingRole.READER))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(ErrorCode.DUPLICATE_SHARE.name()));
        }
    }

    @Test
    void findRecipientsOfNote_shouldReturnRecipients_whenUserIsOwner() throws Exception {
        String deletedRecipientUsername = "DeletedRecipient";

        when(sharingService.findRecipientsOfNote(OWNER_ID, NOTE_ID))
                .thenReturn(List.of(
                        recipientResponse(RECIPIENT_ID, RECIPIENT_USERNAME, false),
                        recipientResponse(4L, deletedRecipientUsername, true)));

        mockMvc.perform(get("/notes/{noteId}/shares", NOTE_ID).with(AUTH_USER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].user.username").value(RECIPIENT_USERNAME))
                .andExpect(jsonPath("$[0].deleted").value(false))
                .andExpect(jsonPath("$[1].user.username").value(deletedRecipientUsername))
                .andExpect(jsonPath("$[1].deleted").value(true));
    }

    @Nested
    class ChangeRole {
        private MockHttpServletRequestBuilder changeSharingRoleRequest(SharingRole role) {
            return put("/notes/{noteId}/shares/{recipientId}", NOTE_ID, RECIPIENT_ID).with(AUTH_USER)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonMapper.writeValueAsString(new ChangeSharingRoleRequest(role)));
        }

        @Test
        void shouldReturn204_whenRequestIsValid() throws Exception {
            mockMvc.perform(changeSharingRoleRequest(SharingRole.WRITER))
                    .andExpect(status().isNoContent());

            verify(sharingService)
                    .changeRole(OWNER_ID, NOTE_ID, RECIPIENT_ID, new ChangeSharingRoleRequest(SharingRole.WRITER));
        }

        @Test
        void shouldReturn400_whenNewRoleIsMissing() throws Exception {
            mockMvc.perform(changeSharingRoleRequest(null))
                    .andExpect(status().isBadRequest());

            verifyNoInteractions(sharingService);
        }
    }

    @Nested
    class RevokeAccess {
        private MockHttpServletRequestBuilder revokeAccessRequest() {
            return delete("/notes/{noteId}/shares/{recipientId}", NOTE_ID, RECIPIENT_ID)
                    .with(AUTH_USER);
        }

        @Test
        void shouldReturn204_whenAccessIsRevoked() throws Exception {
            mockMvc.perform(revokeAccessRequest())
                    .andExpect(status().isNoContent());

            verify(sharingService).revokeAccess(OWNER_ID, NOTE_ID, RECIPIENT_ID);
        }

        @Test
        void shouldReturn404_whenShareIsNotFound() throws Exception {
            doThrow(new ShareNotFoundException())
                    .when(sharingService).revokeAccess(OWNER_ID, NOTE_ID, RECIPIENT_ID);

            mockMvc.perform(revokeAccessRequest())
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(ErrorCode.SHARE_NOT_FOUND.name()));
        }
    }
}