package com.quiz.repository;

import com.quiz.model.Player;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PlayerRepository extends JpaRepository<Player, Long> {
    List<Player> findByRoomIdOrderByScoreDesc(Long roomId);
    List<Player> findByRoomIdOrderByJoinedAtAsc(Long roomId);
    Optional<Player> findBySessionId(String sessionId);
    List<Player> findByUserIdOrderByJoinedAtDesc(Long userId);

    /**
     * Used to let a REGISTERED user rejoin the same room and resume their
     * existing Player row (preserving their score) instead of creating a
     * duplicate. Deliberately NOT keyed by nickname: two different people
     * can legitimately pick the same display name in the same room, and
     * matching on nickname would incorrectly merge their identities and
     * scores. Anonymous (no account) joins always get a fresh Player row.
     */
    Optional<Player> findByRoomIdAndUserId(Long roomId, Long userId);
}
