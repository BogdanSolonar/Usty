package com.planning.backend.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

// Таблиця letters: лист у капсулі часу. Автор пише партнерові текст і обирає, коли його доставити.
// До deliver_at отримувач листа не бачить зовсім; у цей час бот повідомляє (notified_at),
// а на головній з'являється конвертик. opened_at — коли отримувач уперше його відкрив.
@Entity
@Table(name = "letters")
public class Letter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "couple_id", nullable = false)
    private Couple couple;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_user_id", nullable = false)
    private User author;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_user_id", nullable = false)
    private User recipient;

    @Column(nullable = false, columnDefinition = "text")
    private String text;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "deliver_at", nullable = false)
    private Instant deliverAt;

    @Column(name = "notified_at")
    private Instant notifiedAt;

    @Column(name = "opened_at")
    private Instant openedAt;

    protected Letter() {
    }

    public Letter(Couple couple, User author, User recipient, String text, Instant deliverAt) {
        this.couple = couple;
        this.author = author;
        this.recipient = recipient;
        this.text = text;
        this.deliverAt = deliverAt;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    // Чи вже настав час листа (тоді отримувач його бачить)
    public boolean isDelivered(Instant now) {
        return !deliverAt.isAfter(now);
    }

    public Long getId() {
        return id;
    }

    public Couple getCouple() {
        return couple;
    }

    public User getAuthor() {
        return author;
    }

    public User getRecipient() {
        return recipient;
    }

    public String getText() {
        return text;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDeliverAt() {
        return deliverAt;
    }

    public Instant getNotifiedAt() {
        return notifiedAt;
    }

    public void setNotifiedAt(Instant notifiedAt) {
        this.notifiedAt = notifiedAt;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }

    public void setOpenedAt(Instant openedAt) {
        this.openedAt = openedAt;
    }
}
