package com.planning.backend.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.planning.backend.entity.CoupleQuestion;

// Питання тижня, поставлені парам. Вибірки — в межах пари.
public interface CoupleQuestionRepository extends JpaRepository<CoupleQuestion, Long> {

    Optional<CoupleQuestion> findByIdAndCouple_Id(Long id, Long coupleId);

    // Останнє (поточне) питання пари
    Optional<CoupleQuestion> findFirstByCouple_IdOrderByAskedAtDesc(Long coupleId);

    // Архів: свіжі зверху, сторінками
    List<CoupleQuestion> findByCouple_IdOrderByAskedAtDesc(Long coupleId, Pageable page);

    long countByCouple_Id(Long coupleId);

    // Які номери з банки вже були в цієї пари (щоб не повторюватись)
    @Query("select q.number from CoupleQuestion q where q.couple.id = :coupleId")
    List<Integer> askedNumbers(Long coupleId);

    // Коли всі питання вже були — нове коло: номери від найдавніше поставлених
    @Query("select q.number from CoupleQuestion q where q.couple.id = :coupleId group by q.number order by max(q.askedAt) asc")
    List<Integer> numbersByOldestAsk(Long coupleId, Pageable page);
}
