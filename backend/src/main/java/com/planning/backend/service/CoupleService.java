package com.planning.backend.service;

import java.time.LocalDate;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planning.backend.dto.couple.CoupleResponse;
import com.planning.backend.entity.Couple;
import com.planning.backend.security.CurrentUser;
import com.planning.backend.service.milestones.Milestones;

// Моя пара: "наша дата", сьогоднішні й наступна красиві дати (лічильник на головній)
@Service
public class CoupleService {

    private final CurrentUser currentUser;

    public CoupleService(CurrentUser currentUser) {
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public CoupleResponse mine() {
        Couple couple = currentUser.get().getCouple();
        LocalDate since = couple.getTogetherSince();
        LocalDate today = LocalDate.now();
        return new CoupleResponse(since, Milestones.on(since, today), Milestones.next(since, today));
    }
}
