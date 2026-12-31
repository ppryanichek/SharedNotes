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
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * Сервис управления расшаренными заметками текущего пользователя: CRUD-операции над {@link NoteShare}
 */
@Transactional(readOnly = true)
@RequiredArgsConstructor
@Service
public class SharingService {
    private final NoteShareRepository noteShareRepository;
    private final NoteService noteService;
    private final UserService userService;

    /**
     * Ищет заметки, к которым пользователю предоставлен доступ.
     * <p> Убирает пробелы по краям. Если поле {@code text} null – приводит его к пустой строке.
     * <p> Если поле {@code text} пустая строка – ищет все заметки, к которым пользователю предоставлен доступ.
     * <p> Заметки мягко удалённых владельцев не попадают в результат.
     *
     * @param currentUserId id текущего пользователя.
     * @param text          искомый текст.
     * @param pageable параметры пагинации:
     *                 <ul>
     *                     <li>{@code page} — номер (индекс) страницы,</li>
     *                     <li>{@code size} — размер страницы,</li>
     *                     <li>{@code sort} — параметры сортировки.</li>
     *                 </ul>
     * @return страница с заметками, их владельцами и ролью доступа.
     */
    public Page<SharedNoteResponse> findSharedWithMe(Long currentUserId, String text, Pageable pageable) {
        String searchText = Objects.requireNonNullElse(text, "").strip();

        return noteShareRepository
                .findAllByRecipient(currentUserId, searchText, pageable)
                .map(SharedNoteResponse::from);
    }

    /**
     * Возвращает пользователей, которым предоставлен доступ к данной заметке, отсортированных по имени.
     * <p> Получатели с удалённым аккаунтом возвращаются намеренно (с признаком {@code deleted}),
     * чтобы владелец мог отозвать доступ или изменить роль.
     *
     * @return получатели с ролью доступа и признаком удаления аккаунта.
     * @throws NoteNotFoundException если заметки нет или она принадлежит другому пользователю.
     */
    public List<RecipientResponse> findRecipientsOfNote(Long currentUserId, Long noteId) {
        noteService.checkOwnership(currentUserId, noteId);

        return noteShareRepository
                .findRecipientsOfNote(noteId)
                .stream()
                .map(RecipientResponse::from)
                .toList();
    }

    /**
     * Выдаёт пользователю доступ к заметке с указанной ролью. Выдавать доступ может только владелец заметки.
     * <p> Получатель ищется по имени пользователя, так как id другого пользователя владельцу неизвестен.
     *
     * @param request запрос на выдачу доступа:
     *                 <ul>
     *                     <li>{@code recipientUsername} — имя пользователя получателя,</li>
     *                     <li>{@code role}     — роль доступа.</li>
     *                 </ul>
     * @return информация о получателе: роль доступа и признак удаления аккаунта.
     * @throws NoteNotFoundException   если заметки нет или она принадлежит другому пользователю.
     * @throws UserNotFoundException   если пользователь с указанным username не существует или мягко удалён.
     * @throws SelfShareException      если владелец выдаёт доступ самому себе.
     * @throws DuplicateShareException если доступ уже выдан, в том числе параллельным запросом.
     */
    @Transactional
    public RecipientResponse shareWith(Long currentUserId, Long noteId, ShareRequest request) {
        NoteEntity note = noteService.getOwnedNote(currentUserId, noteId);
        UserEntity recipient = userService.getUserByUsernameOrThrow(request.recipientUsername());

        if (Objects.equals(currentUserId, recipient.getId())) {
            throw new SelfShareException();
        }

        if (noteShareRepository.existsById(new NoteShareId(noteId, recipient.getId()))) {
            throw new DuplicateShareException();
        }

        NoteShare noteShare = NoteShare.builder()
                .note(note)
                .recipient(recipient)
                .role(request.role())
                .build();

        try {
            noteShareRepository.saveAndFlush(noteShare);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateShareException(e);
        }

        return RecipientResponse.from(noteShare);
    }

    /**
     * Обновляет поля заметки, к которой текущему пользователю предоставлен доступ на запись.
     *
     * @param request поля для изменения:
     *                <ul>
     *                    <li>{@code title} оглавление,</li>
     *                    <li>{@code body} основной текст.</li>
     *                </ul>
     * @return обновлённая заметка.
     * @throws NoteNotFoundException          если у пользователя нет доступа к заметке или её владелец удалён.
     * @throws SharePermissionDeniedException если недостаточно прав доступа (для записи).
     */
    @Transactional
    public NoteResponse updateSharedNote(Long currentUserId, Long noteId, UpdateNoteRequest request) {
        NoteShare share = noteShareRepository.findByNoteAndRecipient(noteId, currentUserId)
                .orElseThrow(() -> new NoteNotFoundException(noteId));

        if (!share.getRole().hasPermission(SharingPermission.WRITE)) {
            throw new SharePermissionDeniedException();
        }

        NoteEntity note = share.getNote();

        note.update(request.title(), request.body());

        noteShareRepository.flush();

        return NoteResponse.from(note);
    }

    /**
     * Изменяет роль пользователя для конкретной заметки.
     * <p> Если новая роль совпадает с текущей, ничего не происходит, ошибки нет.
     * <p> Получатель задаётся по id, потому что его аккаунт может быть мягко удалён (по имени его не найти).
     *
     * @param request новая роль пользователя.
     * @throws NoteNotFoundException   если заметки нет или она принадлежит другому пользователю.
     * @throws ShareNotFoundException  если у указанного получателя нет доступа к заметке.
     */
    @Transactional
    public void changeRole(Long currentUserId, Long noteId, Long recipientId, ChangeSharingRoleRequest request) {
        noteService.checkOwnership(currentUserId, noteId);

        NoteShare share = noteShareRepository.findByNoteAndRecipient(noteId, recipientId)
                .orElseThrow(ShareNotFoundException::new);

        share.setRole(request.newRole());
    }

    /**
     * Отзывает доступ к заметке у пользователя.
     * <p> Работает и для получателей с удалённым аккаунтом. 
     * Повторный отзыв приводит к {@link ShareNotFoundException}.
     *
     * @throws NoteNotFoundException  если заметки нет или она принадлежит другому пользователю.
     * @throws ShareNotFoundException если у указанного получателя нет доступа к заметке.
     */
    @Transactional
    public void revokeAccess(Long currentUserId, Long noteId, Long recipientId) {
        noteService.checkOwnership(currentUserId, noteId);

        NoteShare share = noteShareRepository.findByNoteAndRecipient(noteId, recipientId)
                .orElseThrow(ShareNotFoundException::new);

        noteShareRepository.delete(share);
    }
}
