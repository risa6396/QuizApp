package com.quiz.service;

import com.quiz.dto.ManualQuizRequest;
import com.quiz.dto.QuizSummaryDTO;
import com.quiz.exception.ResourceNotFoundException;
import com.quiz.model.Question;
import com.quiz.model.Quiz;
import com.quiz.model.User;
import com.quiz.repository.QuizRepository;
import com.quiz.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class QuizService {

    private final QuizRepository quizRepository;
    private final UserRepository userRepository;

    /**
     * Returns lightweight summaries of only the quizzes this user is allowed
     * to see/host (public ones, the ownerless demo quiz, or their own private
     * ones) — never another host's private quiz. Built inside the
     * transaction so accessing the lazy questions collection for the count
     * doesn't trigger a lazy-init exception after the session closes.
     */
    @Transactional(readOnly = true)
    public List<QuizSummaryDTO> listVisibleTo(Long userId) {
        return quizRepository.findVisibleTo(userId).stream()
                .map(q -> new QuizSummaryDTO(
                        q.getId(), q.getTitle(), q.getDescription(), q.getQuestions().size(),
                        q.isPublicQuiz(), q.getOwner() == null ? null : q.getOwner().getUsername()))
                .collect(Collectors.toList());
    }

    /** Full quiz with questions eagerly loaded (see QuizRepository.findByIdWithQuestions), safe to serialize as-is. */
    @Transactional(readOnly = true)
    public Quiz getById(Long id) {
        return quizRepository.findByIdWithQuestions(id)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found: " + id));
    }

    @Transactional
    public Quiz createManual(ManualQuizRequest req) {
        User owner = resolveOwner(req.getOwnerUserId());
        Quiz quiz = Quiz.builder()
                .title(req.getTitle())
                .description(req.getDescription())
                .publicQuiz(req.isPublicQuiz())
                .owner(owner)
                .build();

        List<Question> questions = req.getQuestions().stream().map(qi -> Question.builder()
                .text(qi.getText())
                .optionA(qi.getOptionA()).optionB(qi.getOptionB())
                .optionC(qi.getOptionC()).optionD(qi.getOptionD())
                .correctOption(qi.getCorrectOption())
                .points(qi.getPoints() > 0 ? qi.getPoints() : 100)
                .timeLimitSeconds(qi.getTimeLimitSeconds() > 0 ? qi.getTimeLimitSeconds() : 20)
                .questionOrder(qi.getQuestionOrder())
                .quiz(quiz)
                .build()).collect(Collectors.toList());

        quiz.getQuestions().addAll(questions);
        return quizRepository.save(quiz);
    }

    public Quiz save(Quiz quiz) {
        return quizRepository.save(quiz);
    }

    private User resolveOwner(Long ownerUserId) {
        if (ownerUserId == null) return null;
        return userRepository.findById(ownerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + ownerUserId));
    }
}
