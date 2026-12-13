package com.eugene.sharednotes.sharing;


import com.eugene.sharednotes.common.Role;
import com.eugene.sharednotes.note.dto.NoteResponse;
import com.eugene.sharednotes.note.dto.UpdateNoteRequest;
import com.eugene.sharednotes.sharing.dto.PublicUserResponse;
import com.eugene.sharednotes.sharing.dto.SharedNoteResponse;
import com.eugene.sharednotes.sharing.exceptions.SharePermissionDeniedException;
import com.eugene.sharednotes.support.ControllerTestBase;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SharedNotesController.class)
class SharedNotesControllerTest extends ControllerTestBase {
    private static final Long USER_ID = 1L;
    private static final Long OWNER_ID = 2L;
    private static final Long NOTE_ID = 3L;
    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T12:00:00Z");

    private static final RequestPostProcessor AUTH_USER = authAs(USER_ID, Role.USER);

    @MockitoBean
    private SharingService sharingService;

    @Nested
    class FindSharedWithMe {
        private SharedNoteResponse sharedNoteResponse() {
            return new SharedNoteResponse(
                    new NoteResponse(NOTE_ID, "Title", "Body", FIXED_NOW, FIXED_NOW),
                    new PublicUserResponse(OWNER_ID, "Owner"),
                    SharingRole.READER);
        }

        private MockHttpServletRequestBuilder findByTextRequest(String text) {
            MockHttpServletRequestBuilder request = get("/shared-notes").with(AUTH_USER);
            if (text != null) {
                request.param("text", text);
            }
            return request;
        }

        @Test
        void shouldApplyDefaultPagination_whenPageParamsAreMissing() throws Exception {
            when(sharingService
                    .findSharedWithMe(eq(USER_ID), isNull(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(sharedNoteResponse())));

            mockMvc.perform(findByTextRequest(null))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].note.id").value(NOTE_ID))
                    .andExpect(jsonPath("$.content[0].note.title").value("Title"))
                    .andExpect(jsonPath("$.content[0].note.body").value("Body"))
                    .andExpect(jsonPath("$.content[0].owner.id").value(OWNER_ID))
                    .andExpect(jsonPath("$.content[0].owner.username").value("Owner"))
                    .andExpect(jsonPath("$.content[0].role").value("READER"))
                    .andExpect(jsonPath("$.page.totalElements").value(1));

            ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
            verify(sharingService).findSharedWithMe(eq(USER_ID), isNull(), captor.capture());
            assertThat(captor.getValue())
                    .extracting(Pageable::getPageNumber, Pageable::getPageSize, Pageable::getSort)
                    .containsExactly(0, 20, Sort.by(Sort.Direction.DESC, "note.updatedAt"));
        }

        @Test
        void shouldReturnNotes_whenTextParamIsPresent() throws Exception {
            when(sharingService
                    .findSharedWithMe(eq(USER_ID), eq("Title"), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(sharedNoteResponse())));

            mockMvc.perform(findByTextRequest("Title"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].note.id").value(NOTE_ID))
                    .andExpect(jsonPath("$.content[0].note.title").value("Title"));
        }
    }

    @Nested
    class UpdateSharedNote {

        private MockHttpServletRequestBuilder updateRequest(String title, String body) {
            return patch("/shared-notes/{noteId}", NOTE_ID).with(AUTH_USER)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(jsonMapper.writeValueAsString(new UpdateNoteRequest(title, body)));
        }

        @Test
        void shouldReturn200_whenRequestIsValid() throws Exception {
            when(sharingService
                    .updateSharedNote(USER_ID, NOTE_ID, new UpdateNoteRequest("NewTitle", "NewBody")))
                    .thenReturn(new NoteResponse(NOTE_ID, "NewTitle", "NewBody", FIXED_NOW, FIXED_NOW));

            mockMvc.perform(updateRequest("NewTitle", "NewBody"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(NOTE_ID.intValue()))
                    .andExpect(jsonPath("$.title").value("NewTitle"))
                    .andExpect(jsonPath("$.body").value("NewBody"));
        }

        @Test
        void shouldReturn403_whenRecipientHasNotEnoughPermission() throws Exception {
            when(sharingService.updateSharedNote(eq(USER_ID), eq(NOTE_ID), any(UpdateNoteRequest.class)))
                    .thenThrow(new SharePermissionDeniedException());

            mockMvc.perform(updateRequest("NewTitle", "NewBody"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("INSUFFICIENT_PERMISSION"));
        }
    }
}