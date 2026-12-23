package com.planning.backend.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.planning.backend.entity.Letter;

// Доступ до таблиці letters (капсула часу). Вибірки — в межах пари.
public interface LetterRepository extends JpaRepository<Letter, Long> {

    Optional<Letter> findByIdAndCouple_Id(Long id, Long coupleId);

    // Чекають на мене: час настав, ще не відкриті (майбутніх отримувач не бачить), найстаріший першим
    @Query("""
            select l from Letter l
            where l.couple.id = :coupleId and l.recipient.id = :recipientId
              and l.deliverAt <= :now and l.openedAt is null
            order by l.deliverAt asc
            """)
    List<Letter> findWaiting(Long coupleId, Long recipientId, Instant now);

    // Час настав, а бот ще не повідомив
    List<Letter> findByDeliverAtLessThanEqualAndNotifiedAtIsNull(Instant now);

    // Видалення пари
    List<Letter> findByCouple_Id(Long coupleId);
}
