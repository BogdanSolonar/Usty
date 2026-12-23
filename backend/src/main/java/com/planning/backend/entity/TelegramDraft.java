package com.planning.backend.entity;

import java.time.Instant;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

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

// Таблиця telegram_drafts: фото з підписом, надіслане боту, поки людина ще не обрала,
// куди його додати (побачення / вішліст / мрія). Вибір "споживає" чернетку рівно один раз —
// так повторне натискання кнопки не створить дубль. Саме фото лежить у Telegram (photo_file_id)
// і завантажується лише після вибору. Видалення користувача видаляє і його чернетки (ON DELETE CASCADE).
@Entity
@Table(name = "telegram_drafts")
public class TelegramDraft {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User author;

    @Column(name = "chat_id", nullable = false)
    private Long chatId;

    @Column(name = "photo_file_id", nullable = false, length = 512)
    private String photoFileId;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected TelegramDraft() {
    }

    public TelegramDraft(User author, long chatId, String photoFileId, String title, String description) {
        this.author = author;
        this.chatId = chatId;
        this.photoFileId = photoFileId;
        this.title = title;
        this.description = description;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public User getAuthor() {
        return author;
    }

    public Long getChatId() {
        return chatId;
    }

    public String getPhotoFileId() {
        return photoFileId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
