package com.eugene.sharednotes.sharing;

import com.eugene.sharednotes.note.NoteEntity;
import com.eugene.sharednotes.note.NoteService;
import com.eugene.sharednotes.note.dto.NoteResponse;
import com.eugene.sharednotes.note.dto.UpdateNoteRequest;
import com.eugene.sharednotes.note.exceptions.NoteNotFoundException;
import com.eugene.sharednotes.sharing.dto.ChangeSharingRoleRequest;
import com.eugene.sharednotes.sharing.dto.RecipientResponse;
import com.eugene.sharednotes.sharing.dto.ShareRequest;
import com.eugene.sharednotes.sharing.dto.SharedNoteResponse;
import com.eugene.sharednotes.sharing.exceptions.DuplicateShareException;
import com.eugene.sharednotes.sharing.exceptions.SelfShareException;
import com.eugene.sharednotes.sharing.exceptions.ShareNotFoundException;
import com.eugene.sharednotes.sharing.exceptions.SharePermissionDeniedException;
import com.eugene.sharednotes.user.UserEntity;
import com.eugene.sharednotes.user.UserService;
import com.eugene.sharednotes.user.exceptions.UserNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static com.eugene.sharednotes.support.TestEntities.note;
import static com.eugene.sharednotes.support.TestEntities.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SharingServiceTest {
    private static final Long NOTE_ID = 10L;

    @Mock
    private NoteShareRepository noteShareRepository;

    @Mock
    private NoteService noteService;

    @Mock
    private UserService userService;

    @InjectMocks
    private SharingService sharingService;

    private UserEntity owner;
    private UserEntity recipient;
    private NoteEntity ownerNote;

    @BeforeEach
    void setUp() {
        owner = user(1L, "Owner", "owner@mail.ru", null);
        recipient = user(2L, "Recipient", "recipient@mail.ru", null);
        ownerNote = note(NOTE_ID, "Note", "ownerNote", owner);
    }

    @Nested
    class FindSharedWithMe {
        @Test
        void shouldMapSharesToResponses() {
            String text = "Note";
            NoteShare share = NoteShare.builder()
                    .note(ownerNote)
                    .recipient(recipient)
                    .role(SharingRole.READER)
                    .build();
            Pageable pageable = PageRequest.of(1, 2);
            Page<NoteShare> page = new PageImpl<>(List.of(share), pageable, 3);

            when(noteShareRepository.findAllByRecipient(
                    recipient.getId(), text, pageable))
                    .thenReturn(page);

            Page<SharedNoteResponse> result = sharingService.findSharedWithMe(
                    recipient.getId(), text, pageable);

            assertThat(result.getTotalElements()).isEqualTo(3);
            assertThat(result.getNumber()).isEqualTo(1);
            assertThat(result.getSize()).isEqualTo(2);

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().getFirst())
                    .extracting(
                            response -> response.note().title(),
                            response -> response.note().body(),
                            response -> response.owner().id(),
                            response -> response.owner().username(),
                            SharedNoteResponse::role)
                    .containsExactly("Note", "ownerNote", owner.getId(), owner.getUsername(), SharingRole.READER);
        }

        static Stream<Arguments> textsToNormalize() {
            return Stream.of(
                    Arguments.of("  Note  ", "Note"),
                    Arguments.of("   ", ""),
                    Arguments.of(null, "")
            );
        }

        @ParameterizedTest(name = "\"{0}\" -> \"{1}\"")
        @MethodSource("textsToNormalize")
        void shouldNormalizeText_beforeSearching(String input, String expected) {
            when(noteShareRepository.findAllByRecipient(
                    recipient.getId(), expected, Pageable.unpaged()))
                    .thenReturn(Page.empty());

            Page<SharedNoteResponse> result = sharingService.findSharedWithMe(
                    recipient.getId(), input, Pageable.unpaged());

            assertThat(result).isEmpty();
            verify(noteShareRepository).findAllByRecipient(recipient.getId(), expected, Pageable.unpaged());
        }
    }

    @Nested
    class FindRecipientsOfNote {

        private RecipientProjection projection(Long userId, String username, SharingRole role, boolean deleted) {
            RecipientProjection projection = mock(RecipientProjection.class);
            when(projection.getUserId()).thenReturn(userId);
            when(projection.getUsername()).thenReturn(username);
            when(projection.getRole()).thenReturn(role);
            when(projection.getDeleted()).thenReturn(deleted);
            return projection;
        }

        @Test
        void shouldMapProjectionsToResponses_inRepositoryOrder() {
            RecipientProjection active = projection(2L, "Recipient", SharingRole.READER, false);
            RecipientProjection deleted = projection(3L, "Bob", SharingRole.WRITER, true);

            when(noteShareRepository.findRecipientsOfNote(NOTE_ID))
                    .thenReturn(List.of(active, deleted));

            List<RecipientResponse> result = sharingService.findRecipientsOfNote(owner.getId(), NOTE_ID);

            assertThat(result)
                    .extracting(
                            response -> response.user().id(),
                            response -> response.user().username(),
                            RecipientResponse::role,
                            RecipientResponse::deleted
                    )
                    .containsExactly(
                            tuple(recipient.getId(), recipient.getUsername(), SharingRole.READER, false),
                            tuple(3L, "Bob", SharingRole.WRITER, true)
                    );
            verify(noteService).checkOwnership(owner.getId(), NOTE_ID);
        }

        @Test
        void shouldReturnEmptyList_whenNoteHasNoRecipients() {
            when(noteShareRepository.findRecipientsOfNote(NOTE_ID))
                    .thenReturn(List.of());

            List<RecipientResponse> result = sharingService.findRecipientsOfNote(owner.getId(), NOTE_ID);

            assertThat(result).isEmpty();
            verify(noteService).checkOwnership(owner.getId(), NOTE_ID);
        }

        @Test
        void shouldThrowNoteNotFoundException_whenNoteIsNotOwnedByCurrentUser() {
            doThrow(new NoteNotFoundException(NOTE_ID))
                    .when(noteService).checkOwnership(owner.getId(), NOTE_ID);

            assertThatThrownBy(() -> sharingService.findRecipientsOfNote(owner.getId(), NOTE_ID))
                    .isInstanceOf(NoteNotFoundException.class);

            verifyNoInteractions(noteShareRepository);
        }
    }

    @Nested
    class ShareWith {
        private static final ShareRequest REQUEST_FOR_RECIPIENT =
                new ShareRequest("Recipient", SharingRole.READER);

        @Test
        void shouldSaveShareAndReturnRecipient_whenDataIsValid() {
            when(noteService.getOwnedNote(owner.getId(), NOTE_ID)).thenReturn(ownerNote);
            when(userService.getUserByUsernameOrThrow("Recipient")).thenReturn(recipient);
            when(noteShareRepository.existsById(new NoteShareId(NOTE_ID, recipient.getId())))
                    .thenReturn(false);

            RecipientResponse result = sharingService.shareWith(owner.getId(), NOTE_ID, REQUEST_FOR_RECIPIENT);

            ArgumentCaptor<NoteShare> captor = ArgumentCaptor.forClass(NoteShare.class);
            verify(noteShareRepository).saveAndFlush(captor.capture());

            NoteShare saved = captor.getValue();
            assertThat(saved.getNote()).isSameAs(ownerNote);
            assertThat(saved.getRecipient()).isSameAs(recipient);
            assertThat(saved.getRole()).isEqualTo(SharingRole.READER);

            assertThat(result)
                    .extracting(
                            response -> response.user().id(),
                            response -> response.user().username(),
                            RecipientResponse::role,
                            RecipientResponse::deleted)
                    .containsExactly(recipient.getId(), recipient.getUsername(), SharingRole.READER, false);
        }

        @Test
        void shouldThrowNoteNotFoundException_whenNoteDoesNotExist() {
            when(noteService.getOwnedNote(owner.getId(), NOTE_ID))
                    .thenThrow(new NoteNotFoundException(NOTE_ID));

            assertThatThrownBy(() -> sharingService.shareWith(owner.getId(), NOTE_ID, REQUEST_FOR_RECIPIENT))
                    .isInstanceOf(NoteNotFoundException.class);

            verifyNoInteractions(noteShareRepository);
        }

        @Test
        void shouldThrowUserNotFoundException_whenRecipientDoesNotExist() {
            when(noteService.getOwnedNote(owner.getId(), NOTE_ID)).thenReturn(ownerNote);
            when(userService.getUserByUsernameOrThrow("Recipient"))
                    .thenThrow(UserNotFoundException.byUsername("Recipient"));

            assertThatThrownBy(() -> sharingService.shareWith(owner.getId(), NOTE_ID, REQUEST_FOR_RECIPIENT))
                    .isInstanceOf(UserNotFoundException.class);

            verifyNoInteractions(noteShareRepository);
        }

        @Test
        void shouldThrowSelfShareException_whenOwnerSharesNoteWithHimself() {
            ShareRequest ownerShareRequest = new ShareRequest("Owner", SharingRole.WRITER);

            when(noteService.getOwnedNote(owner.getId(), NOTE_ID)).thenReturn(ownerNote);
            when(userService.getUserByUsernameOrThrow("Owner")).thenReturn(owner);

            assertThatThrownBy(() -> sharingService.shareWith(owner.getId(), NOTE_ID, ownerShareRequest))
                    .isInstanceOf(SelfShareException.class);

            verifyNoInteractions(noteShareRepository);
        }

        @Test
        void shouldThrowDuplicateShareException_whenNoteSharesWithRecipientTwice() {
            when(noteService.getOwnedNote(owner.getId(), NOTE_ID)).thenReturn(ownerNote);
            when(userService.getUserByUsernameOrThrow("Recipient")).thenReturn(recipient);
            when(noteShareRepository.existsById(new NoteShareId(NOTE_ID, recipient.getId())))
                    .thenReturn(true);

            assertThatThrownBy(() -> sharingService.shareWith(owner.getId(), NOTE_ID, REQUEST_FOR_RECIPIENT))
                    .isInstanceOf(DuplicateShareException.class);

            verify(noteShareRepository, never()).saveAndFlush(any(NoteShare.class));
        }

        @Test
        void shouldThrowDuplicateShareException_whenSaveViolatesPrimaryKey() {
            when(noteService.getOwnedNote(owner.getId(), NOTE_ID)).thenReturn(ownerNote);
            when(userService.getUserByUsernameOrThrow("Recipient")).thenReturn(recipient);
            when(noteShareRepository.existsById(new NoteShareId(NOTE_ID, recipient.getId())))
                    .thenReturn(false);
            when(noteShareRepository.saveAndFlush(any(NoteShare.class)))
                    .thenThrow(new DataIntegrityViolationException("pk violation"));

            assertThatThrownBy(() -> sharingService.shareWith(owner.getId(), NOTE_ID, REQUEST_FOR_RECIPIENT))
                    .isInstanceOf(DuplicateShareException.class)
                    .hasCauseInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Nested
    class UpdateSharedNote {
        private static final UpdateNoteRequest REQUEST = new UpdateNoteRequest("NewTitle", "NewBody");

        @Test
        void shouldUpdateSharedNote_whenRecipientHasWritePermission() {
            NoteEntity note = note(NOTE_ID, "Title", "Body", owner);

            NoteShare share = new NoteShare(note, recipient, SharingRole.WRITER);

            when(noteShareRepository.findByNoteAndRecipient(NOTE_ID, recipient.getId()))
                    .thenReturn(Optional.of(share));

            NoteResponse result = sharingService.updateSharedNote(recipient.getId(), NOTE_ID, REQUEST);

            assertThat(result)
                    .extracting(NoteResponse::id, NoteResponse::title, NoteResponse::body)
                    .containsExactly(NOTE_ID, "NewTitle", "NewBody");

            assertThat(note)
                    .extracting(NoteEntity::getTitle, NoteEntity::getBody)
                    .containsExactly("NewTitle", "NewBody");

            verify(noteShareRepository).flush();
        }

        @Test
        void shouldThrowNoteNotFoundException_whenNoteShareDoesNotExist() {
            when(noteShareRepository.findByNoteAndRecipient(NOTE_ID, recipient.getId()))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> sharingService.updateSharedNote(recipient.getId(), NOTE_ID, REQUEST))
                    .isInstanceOf(NoteNotFoundException.class);

            verify(noteShareRepository, never()).flush();
        }

        @Test
        void shouldThrowSharePermissionDeniedException_whenRecipientHasNoWritePermission() {
            NoteShare share = new NoteShare(ownerNote, recipient, SharingRole.READER);

            when(noteShareRepository.findByNoteAndRecipient(NOTE_ID, recipient.getId()))
                    .thenReturn(Optional.of(share));

            assertThatThrownBy(() -> sharingService.updateSharedNote(recipient.getId(), NOTE_ID, REQUEST))
                    .isInstanceOf(SharePermissionDeniedException.class);

            assertThat(ownerNote)
                    .extracting(NoteEntity::getTitle, NoteEntity::getBody)
                    .containsExactly("Note", "ownerNote");

            verify(noteShareRepository, never()).flush();
        }
    }

    @Nested
    class ChangeRole {
        private static final ChangeSharingRoleRequest CHANGE_SHARING_ROLE_REQUEST =
                new ChangeSharingRoleRequest(SharingRole.WRITER);

        @Test
        void shouldSetNewRole_whenOwnerVerified() {
            NoteShare share = new NoteShare(ownerNote, recipient, SharingRole.READER);

            when(noteShareRepository.findByNoteAndRecipient(NOTE_ID, recipient.getId()))
                    .thenReturn(Optional.of(share));

            sharingService.changeRole(owner.getId(), NOTE_ID, recipient.getId(), CHANGE_SHARING_ROLE_REQUEST);

            assertThat(share.getRole()).isEqualTo(SharingRole.WRITER);

            verify(noteService).checkOwnership(owner.getId(), NOTE_ID);
        }

        @Test
        void shouldKeepRole_whenNewRoleEqualsCurrent() {
            NoteShare share = new NoteShare(ownerNote, recipient, SharingRole.WRITER);

            when(noteShareRepository.findByNoteAndRecipient(NOTE_ID, recipient.getId()))
                    .thenReturn(Optional.of(share));

            sharingService.changeRole(owner.getId(), NOTE_ID, recipient.getId(), CHANGE_SHARING_ROLE_REQUEST);

            assertThat(share.getRole()).isEqualTo(SharingRole.WRITER);

            verify(noteService).checkOwnership(owner.getId(), NOTE_ID);
        }

        @Test
        void shouldThrowNoteNotFoundException_whenOwnershipIsNotConfirmed() {
            doThrow(new NoteNotFoundException(NOTE_ID))
                    .when(noteService).checkOwnership(owner.getId(), NOTE_ID);

            assertThatThrownBy(() ->
                    sharingService.changeRole(owner.getId(), NOTE_ID, recipient.getId(), CHANGE_SHARING_ROLE_REQUEST))
                    .isInstanceOf(NoteNotFoundException.class);

            verifyNoInteractions(noteShareRepository);
        }

        @Test
        void shouldThrowShareNotFoundException_whenNoteShareDoesNotExist() {
            when(noteShareRepository.findByNoteAndRecipient(NOTE_ID, recipient.getId()))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() ->
                    sharingService.changeRole(owner.getId(), NOTE_ID, recipient.getId(), CHANGE_SHARING_ROLE_REQUEST))
                    .isInstanceOf(ShareNotFoundException.class);

            verify(noteService).checkOwnership(owner.getId(), NOTE_ID);
        }
    }

    @Nested
    class RevokeAccess {
        @Test
        void shouldRevokeAccess_whenNoteShareExists() {
            NoteShare share = new NoteShare(ownerNote, recipient, SharingRole.READER);

            when(noteShareRepository.findByNoteAndRecipient(NOTE_ID, recipient.getId()))
                    .thenReturn(Optional.of(share));

            sharingService.revokeAccess(owner.getId(), NOTE_ID, recipient.getId());

            verify(noteShareRepository).delete(share);
            verify(noteService).checkOwnership(owner.getId(), NOTE_ID);
        }

        @Test
        void shouldThrowNoteNotFoundException_whenOwnershipIsNotConfirmed() {
            doThrow(new NoteNotFoundException((NOTE_ID)))
                    .when(noteService).checkOwnership(owner.getId(), NOTE_ID);

            assertThatThrownBy(() ->
                    sharingService.revokeAccess(owner.getId(), NOTE_ID, recipient.getId()))
                    .isInstanceOf(NoteNotFoundException.class);

            verifyNoInteractions(noteShareRepository);
        }

        @Test
        void shouldThrowShareNotFoundException_whenNoteShareDoesNotExist() {
            when(noteShareRepository.findByNoteAndRecipient(NOTE_ID, recipient.getId()))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() ->
                    sharingService.revokeAccess(owner.getId(), NOTE_ID, recipient.getId()))
                    .isInstanceOf(ShareNotFoundException.class);

            verify(noteService).checkOwnership(owner.getId(), NOTE_ID);
            verify(noteShareRepository, never()).delete(any(NoteShare.class));
        }
    }
}