package com.planning.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.planning.backend.entity.QuestionAnswer;

// Відповіді на питання тижня
public interface QuestionAnswerRepository extends JpaRepository<QuestionAnswer, Long> {

    List<QuestionAnswer> findByQuestion_Id(Long questionId);
}
