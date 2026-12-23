package com.planning.backend.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.planning.backend.dto.letter.LetterRequest;
import com.planning.backend.dto.letter.OpenedLetterResponse;
import com.planning.backend.dto.letter.SealedLetterResponse;
import com.planning.backend.entity.Letter;
import com.planning.backend.entity.User;
import com.planning.backend.repository.LetterRepository;
import com.planning.backend.repository.UserRepository;
import com.planning.backend.security.CurrentUser;

// Капсула часу: лист партнерові, який прийде в обраний момент.
// Надісланий лист не можна ні переглянути, ні забрати — він просто в дорозі.
// Отримувач бачить лише ті, чий час настав і які ще не відкриті; текст — лише при відкритті.
// Повідомлення в Telegram у момент доставки шле LetterDelivery.
@Service
public class LetterService {

    static final long MAX_YEARS_AHEAD = 50;

    private final LetterRepository letters;
    private final UserRepository users;
    private final CurrentUser currentUser;

    public LetterService(LetterRepository letters, UserRepository users, CurrentUser currentUser) {
        this.letters = letters;
        this.users = users;
        this.currentUser = currentUser;
    }

    // Конвертики, що чекають на мене (найстаріший — першим)
    @Transactional(readOnly = true)
    public List<SealedLetterResponse> waiting() {
        User me = currentUser.get();
        return letters.findWaiting(me.getCoupleId(), me.getId(), Instant.now()).stream()
                .map(SealedLetterResponse::from)
                .toList();
    }

    // Лист завжди йде другій людині з пари
    @Transactional
    public void send(LetterRequest request) {
        User me = currentUser.get();
        if (request.deliverAt().isAfter(Instant.now().plus(MAX_YEARS_AHEAD * 366, ChronoUnit.DAYS))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Оберіть дату не далі ніж на 50 років");
        }
        User partner = users.findByCouple_IdOrderByIdAsc(me.getCoupleId()).stream()
                .filter(u -> !u.getId().equals(me.getId()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "У пари немає другої людини"));
        letters.save(new Letter(me.getCouple(), me, partner, request.text().trim(), request.deliverAt()));
    }

    // Отримувач відкриває доставлений лист — після цього конвертик зникає з головної.
    // Недоставлений чи чужий — ніби його немає (404).
    @Transactional
    public OpenedLetterResponse open(Long id) {
        User me = currentUser.get();
        Instant now = Instant.now();
        Letter letter = letters.findByIdAndCouple_Id(id, me.getCoupleId())
                .filter(l -> l.getRecipient().getId().equals(me.getId()) && l.isDelivered(now))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Letter not found"));
        if (letter.getOpenedAt() == null) {
            letter.setOpenedAt(now);
        }
        return OpenedLetterResponse.from(letter);
    }
}
