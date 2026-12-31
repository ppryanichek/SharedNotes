package com.eugene.sharednotes.sharing;

import com.eugene.sharednotes.note.NoteEntity;
import com.eugene.sharednotes.support.RepositoryTestBase;
import com.eugene.sharednotes.user.UserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

import static com.eugene.sharednotes.support.TestEntities.note;
import static com.eugene.sharednotes.support.TestEntities.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class NoteShareRepositoryTest extends RepositoryTestBase {
    @Autowired
    private NoteShareRepository noteShareRepository;

    private UserEntity recipient;
    private UserEntity owner;

    @BeforeEach
    void setUp() {
        recipient = persist(user("Recipient", "recipient@mail.ru"));
        owner = persist(user("Owner", "owner@mail.ru"));
    }

    private void share(NoteEntity note, UserEntity recipient) {
        NoteShare ns = NoteShare.builder()
                .note(note)
                .recipient(recipient)
                .role(SharingRole.READER)
                .build();

        persist(ns);
    }

    @Nested
    class findAllByRecipient {
        @Test
        void shouldNotReturnNotes_whenOwnerIsSoftDeleted() {
            UserEntity deletedOwner = persist(user("deletedOwner", "deletedOwner@mail.ru", FIXED_NOW));
            NoteEntity deletedOwnerNote = persist(note("First", "deletedOwnerNote", deletedOwner));
            NoteEntity ownerNote = persist(note("Second", "ownerNote", owner));

            share(deletedOwnerNote, recipient);
            share(ownerNote, recipient);

            Page<NoteShare> result = noteShareRepository.findAllByRecipient(recipient.getId(), "", PageRequest.of(0, 10));

            assertThat(result)
                    .extracting(NoteShare::getNote)
                    .extracting(NoteEntity::getId)
                    .containsExactly(ownerNote.getId());
        }

        @Test
        void shouldExcludeSoftDeletedOwnersNotesFromTotalCount() {
            UserEntity deletedOwner = persist(user("deletedOwner", "deletedOwner@mail.ru", FIXED_NOW));
            NoteEntity deletedOwnerNote = persist(note("First", "deletedOwnerNote", deletedOwner));
            NoteEntity ownerNote1 = persist(note("Second", "ownerNote1", owner));
            NoteEntity ownerNote2 = persist(note("Third", "ownerNote2", owner));
            NoteEntity ownerNote3 = persist(note("Fourth", "ownerNote3", owner));

            share(deletedOwnerNote, recipient);
            share(ownerNote1, recipient);
            share(ownerNote2, recipient);
            share(ownerNote3, recipient);

            Page<NoteShare> result = noteShareRepository.findAllByRecipient(recipient.getId(), "", PageRequest.of(0, 2));

            assertThat(result.getTotalElements()).isEqualTo(3);
            assertThat(result.getTotalPages()).isEqualTo(2);
            assertThat(result.getNumberOfElements()).isEqualTo(2);
        }

        @Test
        void shouldNotReturnNotesSharedWithOtherUsers() {
            UserEntity otherRecipient = persist(user("other", "other@mail.ru"));

            NoteEntity ownerNote1 = persist(note("Second", "ownerNote1", owner));
            NoteEntity ownerNote2 = persist(note("Third", "ownerNote2", owner));

            share(ownerNote1, recipient);
            share(ownerNote2, otherRecipient);

            Page<NoteShare> result = noteShareRepository.findAllByRecipient(recipient.getId(), "", PageRequest.of(0, 10));

            assertThat(result.getContent())
                    .extracting(NoteShare::getNote)
                    .extracting(NoteEntity::getId)
                    .containsExactly(ownerNote1.getId());
        }

        @Test
        void shouldReturnOnlyMatchingNotes_whenTextMatchesPartOfTitle() {
            NoteEntity matching = persist(note("Title", "body", owner));
            NoteEntity other = persist(note("Other", "body", owner));

            share(matching, recipient);
            share(other, recipient);

            Page<NoteShare> result = noteShareRepository
                    .findAllByRecipient(recipient.getId(), "title", PageRequest.of(0, 10));

            assertThat(result.getContent())
                    .extracting(NoteShare::getNote)
                    .extracting(NoteEntity::getId)
                    .containsExactly(matching.getId());
        }

        @Test
        void shouldReturnOnlyMatchingNotes_whenTextMatchesPartOfBody() {
            NoteEntity matching1 = persist(note("Title", "hello txt", owner));
            NoteEntity matching2 = persist(note("Second", "txt again", owner));
            NoteEntity other = persist(note("Third", "nothing", owner));

            share(matching1, recipient);
            share(matching2, recipient);
            share(other, recipient);

            Page<NoteShare> result = noteShareRepository
                    .findAllByRecipient(recipient.getId(), "txt", PageRequest.of(0, 10));

            assertThat(result.getContent())
                    .extracting(NoteShare::getNote)
                    .extracting(NoteEntity::getId)
                    .containsExactlyInAnyOrder(matching1.getId(), matching2.getId());
        }

        @Test
        void shouldReturnMatchingNotes_whenTextDiffersInCase() {
            NoteEntity matching = persist(note("First", "hello txt", owner));
            NoteEntity other = persist(note("Second", "nothing here", owner));

            share(matching, recipient);
            share(other, recipient);

            Page<NoteShare> result = noteShareRepository
                    .findAllByRecipient(recipient.getId(), "TXT", PageRequest.of(0, 10));

            assertThat(result.getContent())
                    .extracting(NoteShare::getNote)
                    .extracting(NoteEntity::getId)
                    .containsExactly(matching.getId());
        }

        @Test
        void shouldReturnNote_whenTitleIsNullAndBodyMatches() {
            NoteEntity withoutTitle = persist(note(null, "hello txt", owner));
            NoteEntity other = persist(note(null, "nothing here", owner));

            share(withoutTitle, recipient);
            share(other, recipient);

            Page<NoteShare> result = noteShareRepository
                    .findAllByRecipient(recipient.getId(), "txt", PageRequest.of(0, 10));

            assertThat(result.getContent())
                    .extracting(NoteShare::getNote)
                    .extracting(NoteEntity::getId)
                    .containsExactly(withoutTitle.getId());
        }
    }

    @Nested
    class FindByNoteAndRecipient {
        @Test
        void shouldReturnNoteShare_whenNoteShareExists() {
            NoteEntity ownerNote = persist(note("Note", "ownerNote", owner));

            share(ownerNote, recipient);

            Optional<NoteShare> result = noteShareRepository.findByNoteAndRecipient(ownerNote.getId(), recipient.getId());

            assertThat(result)
                    .hasValueSatisfying(share ->
                            assertThat(share.getRecipient().getId()).isEqualTo(recipient.getId()));
        }

        @Test
        void shouldNotReturnResult_whenNoteShareDoesNotExist() {
            NoteEntity ownerNote = persist(note("Note", "ownerNote", owner));

            Optional<NoteShare> result = noteShareRepository.findByNoteAndRecipient(ownerNote.getId(), recipient.getId());

            assertThat(result).isEmpty();
        }

        @Test
        void shouldReturnNoteShareOfTheExactSpecifiedNote() {
            NoteEntity ownerNote1 = persist(note("First", "ownerNote", owner));
            NoteEntity ownerNote2 = persist(note("Second", "otherOwnerNote", owner));

            share(ownerNote1, recipient);
            share(ownerNote2, recipient);

            Optional<NoteShare> result = noteShareRepository.findByNoteAndRecipient(ownerNote1.getId(), recipient.getId());

            assertThat(result)
                    .hasValueSatisfying(share ->
                            assertThat(share.getNote().getId()).isEqualTo(ownerNote1.getId()));
        }

        @Test
        void shouldNotReturnResult_whenOwnerIsSoftDeleted() {
            UserEntity deletedOwner = persist(user("deletedOwner", "deletedOwner@mail.ru", FIXED_NOW));
            NoteEntity deletedOwnerNote = persist(note("Note", "deletedOwnerNote", deletedOwner));

            share(deletedOwnerNote, recipient);

            Optional<NoteShare> result = noteShareRepository.findByNoteAndRecipient(deletedOwnerNote.getId(), recipient.getId());

            assertThat(result).isEmpty();
        }

        @Test
        void shouldReturnNoteShareOfTheExactSpecifiedRecipient() {
            UserEntity otherRecipient = persist(user("OtherRecipient", "otherRecipient@mail.ru"));
            NoteEntity ownerNote = persist(note("Note", "ownerNote", owner));

            share(ownerNote, otherRecipient);
            share(ownerNote, recipient);

            Optional<NoteShare> result = noteShareRepository.findByNoteAndRecipient(ownerNote.getId(), recipient.getId());

            assertThat(result)
                    .hasValueSatisfying(share ->
                            assertThat(share.getRecipient().getId()).isEqualTo(recipient.getId()));
        }
    }

    @Nested
    class FindRecipientsOfNote {
        @Test
        void shouldReturnListOfRecipients() {
            NoteEntity ownerNote = persist(note("Note", "ownerNote", owner));

            share(ownerNote, recipient);

            List<RecipientProjection> result = noteShareRepository.findRecipientsOfNote(ownerNote.getId());

            assertThat(result).hasSize(1);
            assertThat(result.getFirst())
                    .extracting(
                            RecipientProjection::getUserId,
                            RecipientProjection::getUsername,
                            RecipientProjection::getRole,
                            RecipientProjection::getDeleted)
                    .containsExactly(recipient.getId(), "Recipient", SharingRole.READER, false);
        }

        @Test
        void shouldReturnRecipientsWithCorrectDeletedFlag() {
            UserEntity deletedRecipient = persist(user("DeletedRecipient", "deletedRecipient@mail.ru", FIXED_NOW));
            NoteEntity ownerNote = persist(note("Note", "ownerNote", owner));

            share(ownerNote, recipient);
            share(ownerNote, deletedRecipient);

            List<RecipientProjection> result = noteShareRepository.findRecipientsOfNote(ownerNote.getId());

            assertThat(result)
                    .extracting(
                            RecipientProjection::getUsername,
                            RecipientProjection::getDeleted)
                    .containsExactlyInAnyOrder(
                            tuple("DeletedRecipient", true),
                            tuple("Recipient", false));
        }

        @Test
        void shouldReturnRecipientsSortedByUsername() {
            UserEntity otherRecipient = persist(user("OtherRecipient", "otherRecipient@mail.ru"));
            UserEntity newRecipient = persist(user("NewRecipient", "newRecipient@mail.ru"));
            NoteEntity ownerNote = persist(note("Note", "ownerNote", owner));

            share(ownerNote, recipient);
            share(ownerNote, otherRecipient);
            share(ownerNote, newRecipient);

            List<RecipientProjection> result = noteShareRepository.findRecipientsOfNote(ownerNote.getId());

            assertThat(result)
                    .extracting(RecipientProjection::getUsername)
                    .containsExactly(
                            "NewRecipient",
                            "OtherRecipient",
                            "Recipient");
        }

        @Test
        void shouldNotReturnRecipientsOfOtherNote() {
            UserEntity otherRecipient = persist(user("OtherRecipient", "otherRecipient@mail.ru"));
            NoteEntity ownerNote1 = persist(note("First", "ownerNote", owner));
            NoteEntity ownerNote2 = persist(note("Second", "otherOwnerNote", owner));

            share(ownerNote1, recipient);
            share(ownerNote2, otherRecipient);

            List<RecipientProjection> result = noteShareRepository.findRecipientsOfNote(ownerNote1.getId());

            assertThat(result)
                    .extracting(RecipientProjection::getUsername)
                    .containsExactly("Recipient");
        }
    }
}

