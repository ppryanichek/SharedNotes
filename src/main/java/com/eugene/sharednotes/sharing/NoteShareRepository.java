package com.eugene.sharednotes.sharing;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface NoteShareRepository extends JpaRepository<NoteShare, NoteShareId> {

    @EntityGraph(attributePaths = {"note", "note.owner"})
    @Query("""
            SELECT ns FROM NoteShare ns
            JOIN ns.note n
            JOIN n.owner o
            WHERE ns.recipient.id = :id
            AND o.deletedAt IS NULL
            AND (n.title ILIKE CONCAT('%', :text, '%')
                 OR n.body ILIKE CONCAT('%', :text, '%'))
            """)
    Page<NoteShare> findAllByRecipient(@Param("id") Long recipientId,
                                       @Param("text") String text,
                                       Pageable pageable);


    @Query(value = """
            SELECT ns.user_id as "userId",
                   u.username as username,
                   ns.role as role,
                   u.deleted_at IS NOT NULL as deleted
            FROM note_shares ns
            JOIN users u ON ns.user_id = u.id
            WHERE ns.note_id = :noteId
            ORDER BY u.username
            """, nativeQuery = true)
    List<RecipientProjection> findRecipientsOfNote(@Param("noteId") Long noteId);

    @Query("""
            SELECT ns FROM NoteShare ns
            JOIN FETCH ns.note n
            JOIN n.owner o
            WHERE n.id = :noteId
            AND ns.recipient.id = :recipientId
            AND o.deletedAt IS NULL
            """)
    Optional<NoteShare> findByNoteAndRecipient(@Param("noteId") Long noteId,
                                               @Param("recipientId") Long recipientId);

}