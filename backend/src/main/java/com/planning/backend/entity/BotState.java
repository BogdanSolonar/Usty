package com.planning.backend.entity;

import java.time.Duration;
import java.time.Instant;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

// Таблиця bot_states: що бот зараз чекає від людини (у кожного — щонайбільше одне "зараз").
//   PHOTOS — фото до реалізованого побачення target_id (поки не натиснуто "Завершити");
//   ANSWER — відповідь на питання тижня target_id (наступне текстове повідомлення).
// Стан живе обмежений час від останньої дії (updated_at); видалення користувача видаляє і його стан.
@Entity
@Table(name = "bot_states")
public class BotState {

    public enum Mode {
        PHOTOS(Duration.ofHours(6)), ANSWER(Duration.ofHours(24));

        private final Duration ttl;

        Mode(Duration ttl) {
            this.ttl = ttl;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Mode mode;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    // Повідомлення бота з рядком стану ("додано 3 фото") — щоб замінювати його новим, а не множити
    @Column(name = "status_message_id")
    private Long statusMessageId;

    // Скільки фото додано за цей раз
    @Column(nullable = false)
    private int counter;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BotState() {
    }

    public BotState(User user) {
        this.user = user;
    }

    // Почати нове очікування (попереднє, якщо було, замінюється)
    public void start(Mode mode, Long targetId) {
        this.mode = mode;
        this.targetId = targetId;
        this.statusMessageId = null;
        this.counter = 0;
        touch();
    }

    public boolean isActive(Mode mode, Instant now) {
        return this.mode == mode && updatedAt != null && updatedAt.plus(mode.ttl).isAfter(now);
    }

    public void touch() {
        this.updatedAt = Instant.now();
    }

    public void photoAdded(Long statusMessageId) {
        this.counter++;
        this.statusMessageId = statusMessageId;
        touch();
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Mode getMode() {
        return mode;
    }

    public Long getTargetId() {
        return targetId;
    }

    public Long getStatusMessageId() {
        return statusMessageId;
    }

    public void setStatusMessageId(Long statusMessageId) {
        this.statusMessageId = statusMessageId;
    }

    public int getCounter() {
        return counter;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
