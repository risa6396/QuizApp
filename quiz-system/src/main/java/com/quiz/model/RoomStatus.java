package com.quiz.model;

public enum RoomStatus {
    WAITING,      // room created, players joining
    IN_PROGRESS,  // quiz actively running
    FINISHED      // quiz complete, final leaderboard available
}
