package com.quiz.repository;

import com.quiz.model.Quiz;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface QuizRepository extends JpaRepository<Quiz, Long> {

    /**
     * Eagerly fetches questions in the same query, avoiding a
     * LazyInitializationException when the Quiz is serialized after the
     * transaction/session has closed (open-in-view is disabled on purpose).
     */
    @Query("SELECT DISTINCT q FROM Quiz q LEFT JOIN FETCH q.questions WHERE q.id = :id")
    Optional<Quiz> findByIdWithQuestions(@Param("id") Long id);

    /**
     * Quizzes a given host is allowed to see/use: anything marked public,
     * anything with no owner (the built-in demo quiz, visible to everyone),
     * or anything the requester owns themselves — never another host's
     * private quiz.
     */
    @Query("SELECT q FROM Quiz q WHERE q.publicQuiz = true OR q.owner IS NULL OR q.owner.id = :userId")
    List<Quiz> findVisibleTo(@Param("userId") Long userId);
}
