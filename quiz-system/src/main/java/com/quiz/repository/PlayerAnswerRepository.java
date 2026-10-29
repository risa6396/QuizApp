package com.quiz.repository;

import com.quiz.model.PlayerAnswer;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PlayerAnswerRepository extends JpaRepository<PlayerAnswer, Long> {
    Optional<PlayerAnswer> findByPlayerIdAndQuestionId(Long playerId, Long questionId);
    long countByQuestionId(Long questionId);
}
