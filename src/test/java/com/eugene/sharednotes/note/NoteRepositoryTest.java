package com.eugene.sharednotes.note;

import com.eugene.sharednotes.support.RepositoryTestBase;
import com.eugene.sharednotes.user.UserEntity;
import com.eugene.sharednotes.user.UserRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Duration;

import static com.eugene.sharednotes.support.TestEntities.note;
import static com.eugene.sharednotes.support.TestEntities.user;
import static org.assertj.core.api.Assertions.assertThat;

class NoteRepositoryTest extends RepositoryTestBase {
    @Autowired
    private NoteRepository noteRepository;

    @Autowired
    private UserRepository userRepository;

    @Nested
    class FindByUserAndText {

        @Test
        void shouldReturnNotes_whenTextMatchesPartOfBody() {
            UserEntity existingUser = persist(user("Bob", "bob@mail.ru"));
            NoteEntity note = persist(note("First note", "hello txt", existingUser));
            persist(note(null, "nothing here", existingUser));

            Page<NoteEntity> result = noteRepository
                    .findByUserWhereTitleOrBodyLikeText(existingUser.getId(), "txt", Pageable.unpaged());

            assertThat(result)
                    .extracting(NoteEntity::getId)
                    .containsExactly(note.getId());
        }

        @Test
        void shouldReturnNotes_whenTextMatchesPartOfTitle() {
            UserEntity existingUser = persist(user("Bob", "bob@mail.ru"));
            NoteEntity note = persist(note("First note", "hello txt", existingUser));
            persist(note(null, "nothing here", existingUser));

            Page<NoteEntity> result = noteRepository
                    .findByUserWhereTitleOrBodyLikeText(existingUser.getId(), "note", Pageable.unpaged());

            assertThat(result)
                    .extracting(NoteEntity::getId)
                    .containsExactly(note.getId());
        }

        @Test
        void shouldReturnNotes_whenTextMatchesPartOfBodyIgnoringCase() {
            UserEntity existingUser = persist(user("Bob", "bob@mail.ru"));
            NoteEntity note = persist(note("First note", "hello txt", existingUser));
            persist(note(null, "nothing here", existingUser));

            Page<NoteEntity> result = noteRepository
                    .findByUserWhereTitleOrBodyLikeText(existingUser.getId(), "TXT", Pageable.unpaged());

            assertThat(result)
                    .extracting(NoteEntity::getId)
                    .containsExactly(note.getId());
        }

        @Test
        void shouldReturnAllNotes_whenSeveralNotesMatch() {
            UserEntity existingUser = persist(user("Bob", "bob@mail.ru"));
            NoteEntity note1 = persist(note("First note", "txt1", existingUser));
            NoteEntity note2 = persist(note("Second note", "txt2", existingUser));
            persist(note(null, "nothing here", existingUser));

            Page<NoteEntity> result = noteRepository
                    .findByUserWhereTitleOrBodyLikeText(existingUser.getId(), "txt", Pageable.unpaged());

            assertThat(result)
                    .extracting(NoteEntity::getId)
                    .containsExactlyInAnyOrder(note1.getId(), note2.getId());
        }

        @Test
        void shouldNotReturnOtherUsersNotes_whenTextMatchesTheirNotes() {
            UserEntity bob = persist(user("Bob", "bob@mail.ru"));
            UserEntity eugene = persist(user("Eugene", "eugene@mail.ru"));
            NoteEntity bobNote = persist(note("Bob note", "txt", bob));
            persist(note("Eugene note", "txt", eugene));

            Page<NoteEntity> result = noteRepository
                    .findByUserWhereTitleOrBodyLikeText(bob.getId(), "txt", Pageable.unpaged());

            assertThat(result)
                    .extracting(NoteEntity::getId)
                    .containsExactly(bobNote.getId());
        }

        @Test
        void shouldReturnAllUserNotes_whenTextIsEmpty() {
            UserEntity existingUser = persist(user("Bob", "bob@mail.ru"));
            NoteEntity note1 = persist(note("Title", "body", existingUser));
            NoteEntity note2 = persist(note(null, "body", existingUser));

            Page<NoteEntity> result = noteRepository
                    .findByUserWhereTitleOrBodyLikeText(existingUser.getId(), "", Pageable.unpaged());

            assertThat(result)
                    .extracting(NoteEntity::getId)
                    .containsExactlyInAnyOrder(note1.getId(), note2.getId());
        }
    }

    @Test
    void shouldNotReturnNotes_whenUserHasBeenHardDeleted() {
        UserEntity existingUser = user("Bob", "bob@mail.ru");
        existingUser.setDeletedAt(FIXED_NOW.minus(Duration.ofDays(1)));
        persist(existingUser);
        persist(note("Title", "txt", existingUser));
        persist(note("Title", "txt", existingUser));

        userRepository.deleteSoftDeletedBefore(FIXED_NOW);
        long notesCount = noteRepository.count();

        assertThat(notesCount).isZero();
    }
}