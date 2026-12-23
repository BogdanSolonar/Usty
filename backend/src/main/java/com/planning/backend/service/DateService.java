package com.planning.backend.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.planning.backend.dto.EntryRequest;
import com.planning.backend.dto.date.CompleteRequest;
import com.planning.backend.dto.date.DateResponse;
import com.planning.backend.dto.date.PlanRequest;
import com.planning.backend.dto.user.UserResponse;
import com.planning.backend.entity.DateIdea;
import com.planning.backend.entity.DatePhoto;
import com.planning.backend.entity.DateStatus;
import com.planning.backend.entity.User;
import com.planning.backend.repository.DateRepository;
import com.planning.backend.security.CurrentUser;
import com.planning.backend.service.NotificationService.PlannedDate;

// Побачення: ідея -> "Реалізувати" (дата + примітка, сповіщення в Telegram) -> "Реалізовано" (Історія).
//
// Таємне побачення ("Реалізувати" з позначкою "таємне"): той, хто запланував, бачить усе як завжди.
// Партнер до "Реалізовано" бачить два записи: у запланованих — "Таємне побачення" лише з датою,
// підказкою та ініціатором, а саму ідею — далі серед ідей, ніби її ніхто не брав, щоб не вгадати.
// Це забезпечує бекенд: назва, фото й опис таємного побачення партнерові не надсилаються взагалі.
@Service
public class DateService {

    static final String SECRET_TITLE = "Таємне побачення";

    private final DateRepository dates;
    private final CurrentUser currentUser;
    private final ImageStorageService imageStorage;
    private final DatePhotoService photoService;
    private final NotificationService notifications;
    private final ImageSizeService imageSizes;

    public DateService(DateRepository dates, CurrentUser currentUser, ImageStorageService imageStorage,
            DatePhotoService photoService, NotificationService notifications, ImageSizeService imageSizes) {
        this.dates = dates;
        this.currentUser = currentUser;
        this.imageStorage = imageStorage;
        this.photoService = photoService;
        this.notifications = notifications;
        this.imageSizes = imageSizes;
    }

    // Активні: спершу заплановані (найближчі першими), потім ідеї (нові першими)
    @Transactional(readOnly = true)
    public List<DateResponse> active() {
        User me = currentUser.get();
        List<DateIdea> found = dates.findByCouple_IdAndStatusInOrderByCreatedAtDesc(me.getCoupleId(),
                EnumSet.of(DateStatus.IDEA, DateStatus.PLANNED));

        List<DateResponse> result = new ArrayList<>();
        long hiddenId = 0; // від'ємні id для прихованих: -1, -2… за порядком дат, а не ідей
        List<DateIdea> planned = found.stream()
                .filter(d -> d.getStatus() == DateStatus.PLANNED)
                .sorted(Comparator.comparing(DateIdea::getPlannedDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        for (DateIdea d : planned) {
            result.add(hiddenFrom(d, me) ? hiddenView(d, --hiddenId) : toResponse(d));
        }
        // Ідеї (нові першими); чуже таємне побачення лишається тут на своєму місці як звичайна ідея
        found.stream()
                .filter(d -> d.getStatus() == DateStatus.IDEA || hiddenFrom(d, me))
                .map(d -> view(d, me))
                .forEach(result::add);
        return result;
    }

    @Transactional(readOnly = true)
    public List<DateResponse> history() {
        return dates.findByCouple_IdAndStatusOrderByCompletedAtDescIdDesc(currentUser.coupleId(), DateStatus.COMPLETED)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public DateResponse get(Long id) {
        return view(findOr404(id), currentUser.get());
    }

    @Transactional
    public DateResponse create(EntryRequest request) {
        User me = currentUser.get();
        DateIdea date = new DateIdea();
        date.setCreatedBy(me); // автор — той, хто зараз увійшов
        date.setCouple(me.getCouple()); // і побачення належить його парі
        copyFields(request, date);
        return toResponse(dates.save(date));
    }

    @Transactional
    public DateResponse update(Long id, EntryRequest request) {
        DateIdea date = findEditable(id);
        String oldCover = date.getCoverImageUrl();
        copyFields(request, date);
        if (oldCover != null && !oldCover.equals(date.getCoverImageUrl())) {
            imageStorage.deleteIfLocal(oldCover);
        }
        return toResponse(date);
    }

    // Видаляє побачення, його фото з бази (каскадом) і всі файли з диска
    @Transactional
    public void delete(Long id) {
        DateIdea date = findEditable(id);
        List<String> files = date.getPhotos().stream().map(DatePhoto::getPhotoUrl).toList();
        String cover = date.getCoverImageUrl();
        dates.delete(date);
        imageStorage.deleteIfLocal(cover);
        files.forEach(imageStorage::deleteIfLocal);
    }

    // "Реалізувати": обрана дата + примітка, фіксуємо ініціатора і шлемо сповіщення в Telegram.
    // У таємного побачення сповіщення без назви, а примітка — підказка для партнера.
    @Transactional
    public DateResponse plan(Long id, PlanRequest request) {
        DateIdea date = findEditable(id);
        if (date.getStatus() == DateStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Date is already completed");
        }
        if (request.plannedDate().isBefore(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Planned date is in the past");
        }
        User me = currentUser.get();
        date.setStatus(DateStatus.PLANNED);
        date.setPlannedDate(request.plannedDate());
        date.setPlannedNote(blankToNull(request.note()));
        date.setInitiatedBy(me);
        date.setSecret(request.isSecret());

        notifications.datePlanned(
                new PlannedDate(date.getTitle(), date.getPlannedDate(), date.getPlannedNote(), me.getName(),
                        date.isSecret()),
                notifications.recipients(me.getCoupleId()));
        return toResponse(date);
    }

    // Скасувати план: побачення знову стає просто ідеєю
    @Transactional
    public DateResponse cancelPlan(Long id) {
        DateIdea date = findEditable(id);
        if (date.getStatus() != DateStatus.PLANNED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Date is not planned");
        }
        date.setStatus(DateStatus.IDEA);
        date.setPlannedDate(null);
        date.setPlannedNote(null);
        date.setInitiatedBy(null);
        date.setSecret(false);
        return toResponse(date);
    }

    // "Реалізовано": побачення переходить в Історію вже як звичайне (таємниця розкривається).
    // Якщо його не планували через календар, ініціатором вважається той, хто натиснув "Реалізовано".
    @Transactional
    public DateResponse complete(Long id, CompleteRequest request) {
        DateIdea date = findEditable(id);
        if (request.completedAt().isAfter(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Completion date is in the future");
        }
        if (date.getInitiatedBy() == null) {
            date.setInitiatedBy(currentUser.get());
        }
        date.setStatus(DateStatus.COMPLETED);
        date.setCompletedAt(request.completedAt());
        date.setSecret(false);
        return toResponse(date);
    }

    // Чуже (з іншої пари) побачення виглядає так само, як неіснуюче — 404
    DateIdea findOr404(Long id) {
        return dates.findByIdAndCouple_Id(id, currentUser.coupleId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Date " + id + " not found"));
    }

    // Змінювати таємне побачення до "Реалізовано" може лише той, хто його запланував:
    // інакше партнер міг би перепланувати, видалити чи "реалізувати" ідею і зіпсувати сюрприз
    private DateIdea findEditable(Long id) {
        DateIdea date = findOr404(id);
        if (hiddenFrom(date, currentUser.get())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ця ідея зараз недоступна для змін");
        }
        return date;
    }

    // Таємне побачення, яке запланував не я: його зміст від мене прихований
    static boolean hiddenFrom(DateIdea d, User me) {
        return d.isSecret() && d.getStatus() == DateStatus.PLANNED && d.getInitiatedBy() != null
                && !d.getInitiatedBy().getId().equals(me.getId());
    }

    // Як побачення виглядає для мене: чуже таємне — як звичайна незапланована ідея
    private DateResponse view(DateIdea d, User me) {
        return hiddenFrom(d, me) ? asIdea(d) : toResponse(d);
    }

    private DateResponse toResponse(DateIdea d) {
        return response(d, d.getStatus(), d.getPlannedDate(), d.getPlannedNote(), d.getInitiatedBy(), d.isSecret());
    }

    private DateResponse asIdea(DateIdea d) {
        return response(d, DateStatus.IDEA, null, null, null, false);
    }

    private DateResponse response(DateIdea d, DateStatus status, LocalDate plannedDate, String plannedNote,
            User initiatedBy, boolean secret) {
        return new DateResponse(d.getId(), d.getTitle(), d.getDescription(), d.getCoverImageUrl(),
                imageSizes.sizeOf(d.getCoverImageUrl()), status,
                d.getCreatedAt(), UserResponse.from(d.getCreatedBy()), plannedDate, plannedNote,
                UserResponse.from(initiatedBy), d.getCompletedAt(),
                d.getPhotos().stream().map(photoService::toResponse).toList(), secret, false);
    }

    // Таємне побачення очима партнера: лише дата, підказка й ініціатор (він же "автор" запису)
    private static DateResponse hiddenView(DateIdea d, long hiddenId) {
        UserResponse initiator = UserResponse.from(d.getInitiatedBy());
        return new DateResponse(hiddenId, SECRET_TITLE, null, null, null, DateStatus.PLANNED, null, initiator,
                d.getPlannedDate(), d.getPlannedNote(), initiator, null, List.of(), true, true);
    }

    private static void copyFields(EntryRequest request, DateIdea date) {
        date.setTitle(request.cleanTitle());
        date.setDescription(request.cleanDescription());
        date.setCoverImageUrl(request.cleanImageUrl());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
