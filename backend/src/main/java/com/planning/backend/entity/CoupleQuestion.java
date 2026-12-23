package com.planning.backend.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

// Таблиця couple_questions: питання тижня, яке бот поставив парі (з банки питань).
// Текст зберігається тут же — архів не зміниться, навіть якщо банку колись відредагують.
// Відповіді — question_answers; партнерову відповідь видно лише після своєї.
@Entity
@Table(name = "couple_questions")
public class CoupleQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "couple_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Couple couple;

    // Номер питання в банці (1…500)
    @Column(nullable = false)
    private int number;

    @Column(nullable = false, columnDefinition = "text")
    private String text;

    @Column(name = "asked_at", nullable = false)
    private Instant askedAt;

    @OneToMany(mappedBy = "question")
    @OrderBy("createdAt ASC")
    private List<QuestionAnswer> answers = new ArrayList<>();

    protected CoupleQuestion() {
    }

    public CoupleQuestion(Couple couple, int number, String text, Instant askedAt) {
        this.couple = couple;
        this.number = number;
        this.text = text;
        this.askedAt = askedAt;
    }

    public Long getId() {
        return id;
    }

    public Couple getCouple() {
        return couple;
    }

    public int getNumber() {
        return number;
    }

    public String getText() {
        return text;
    }

    public Instant getAskedAt() {
        return askedAt;
    }

    public List<QuestionAnswer> getAnswers() {
        return answers;
    }
}
