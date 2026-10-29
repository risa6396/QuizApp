package com.quiz.service;

import com.quiz.model.Question;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Scoring rule:
 *  - Wrong answer or no answer: 0 points.
 *  - Correct answer: base points (from the question) + a speed bonus that
 *    linearly decays from speedBonusMax (answered instantly) to 0
 *    (answered right at the time limit).
 */
@Service
public class ScoringService {

    @Value("${app.quiz.speed-bonus-max-points:50}")
    private int speedBonusMax;

    public int calculatePoints(Question question, boolean correct, long responseTimeMs) {
        if (!correct) return 0;

        long limitMs = question.getTimeLimitSeconds() * 1000L;
        long clamped = Math.max(0, Math.min(responseTimeMs, limitMs));
        double remainingFraction = 1.0 - ((double) clamped / (double) limitMs);
        int speedBonus = (int) Math.round(speedBonusMax * remainingFraction);

        return question.getPoints() + speedBonus;
    }
}
