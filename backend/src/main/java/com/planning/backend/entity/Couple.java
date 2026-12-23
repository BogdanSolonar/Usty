package com.planning.backend.entity;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

// Таблиця couples: пара — головна межа даних.
// Двоє користувачів (users.couple_id) і все їхнє (dates, wishlist_items, dreams, letters — теж з couple_id)
// належать одній парі; інші пари цих даних не бачать.
@Entity
@Table(name = "couples")
public class Couple {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // "Наша дата": з якого дня пара разом (лічильник на головній і красиві дати)
    @Column(name = "together_since")
    private LocalDate togetherSince;

    // Коли бот востаннє привітав пару з красивою датою — щоб не вітати двічі за день
    @Column(name = "milestone_notified_on")
    private LocalDate milestoneNotifiedOn;

    // Коли бот надішле наступне питання тижня (випадковий момент наступного тижня)
    @Column(name = "next_question_at")
    private Instant nextQuestionAt;

    // Коли бот востаннє надіслав "спогад дня" — щоб не повторювати того ж дня
    @Column(name = "memory_notified_on")
    private LocalDate memoryNotifiedOn;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public LocalDate getTogetherSince() {
        return togetherSince;
    }

    public void setTogetherSince(LocalDate togetherSince) {
        this.togetherSince = togetherSince;
    }

    public LocalDate getMilestoneNotifiedOn() {
        return milestoneNotifiedOn;
    }

    public void setMilestoneNotifiedOn(LocalDate milestoneNotifiedOn) {
        this.milestoneNotifiedOn = milestoneNotifiedOn;
    }

    public Instant getNextQuestionAt() {
        return nextQuestionAt;
    }

    public void setNextQuestionAt(Instant nextQuestionAt) {
        this.nextQuestionAt = nextQuestionAt;
    }

    public LocalDate getMemoryNotifiedOn() {
        return memoryNotifiedOn;
    }

    public void setMemoryNotifiedOn(LocalDate memoryNotifiedOn) {
        this.memoryNotifiedOn = memoryNotifiedOn;
    }
}
