package com.quiz.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

/**
 * Simple 4-option multiple-choice question.
 * correctOption is 0-indexed (0=A, 1=B, 2=C, 3=D) and is NEVER sent to clients
 * before the answer window closes (see dto.QuestionBroadcastDTO).
 */
@Entity
@Table(name = "question")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "quiz_id")
    @JsonIgnore
    private Quiz quiz;

    @Column(nullable = false, length = 1000)
    private String text;

    @Column(name = "option_a") private String optionA;
    @Column(name = "option_b") private String optionB;
    @Column(name = "option_c") private String optionC;
    @Column(name = "option_d") private String optionD;

    @Column(name = "correct_option", nullable = false)
    private int correctOption;

    @Builder.Default
    private int points = 100;

    @Column(name = "time_limit_seconds")
    @Builder.Default
    private int timeLimitSeconds = 20;

    @Column(name = "question_order")
    private int questionOrder;

    public String[] optionsArray() {
        return new String[]{optionA, optionB, optionC, optionD};
    }
}
