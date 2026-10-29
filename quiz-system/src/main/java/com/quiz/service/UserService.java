package com.quiz.service;

import com.quiz.dto.HostedRoomDTO;
import com.quiz.dto.QuizResultDTO;
import com.quiz.exception.ResourceNotFoundException;
import com.quiz.model.Player;
import com.quiz.model.Room;
import com.quiz.repository.PlayerRepository;
import com.quiz.repository.RoomRepository;
import com.quiz.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PlayerRepository playerRepository;
    private final RoomRepository roomRepository;

    /** Full quiz history for a user AS A PLAYER, most recent first, ranked against that room's final standings. */
    @Transactional(readOnly = true)
    public List<QuizResultDTO> getResultHistory(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found: " + userId);
        }
        List<Player> plays = playerRepository.findByUserIdOrderByJoinedAtDesc(userId);

        return plays.stream().map(play -> {
            List<Player> standings = playerRepository.findByRoomIdOrderByScoreDesc(play.getRoom().getId());
            int rank = standings.indexOf(play) + 1;
            return new QuizResultDTO(
                    play.getRoom().getQuiz().getTitle(),
                    play.getRoom().getCode(),
                    play.getScore(),
                    rank,
                    standings.size(),
                    play.getRoom().getStatus().name(),
                    play.getJoinedAt()
            );
        }).collect(Collectors.toList());
    }

    /** Rooms a user has HOSTED, most recent first — separate from their play history, since a host never becomes a Player. */
    @Transactional(readOnly = true)
    public List<HostedRoomDTO> getHostedRooms(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found: " + userId);
        }
        List<Room> rooms = roomRepository.findByHostUserIdOrderByCreatedAtDesc(userId);

        return rooms.stream().map(room -> new HostedRoomDTO(
                room.getCode(),
                room.getQuiz().getTitle(),
                room.getStatus().name(),
                playerRepository.findByRoomIdOrderByScoreDesc(room.getId()).size(),
                room.getCreatedAt()
        )).collect(Collectors.toList());
    }
}

