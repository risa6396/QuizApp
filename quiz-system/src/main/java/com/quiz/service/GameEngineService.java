package com.quiz.service;

import com.quiz.dto.*;
import com.quiz.exception.ForbiddenActionException;
import com.quiz.exception.InvalidRoomStateException;
import com.quiz.exception.ResourceNotFoundException;
import com.quiz.model.*;
import com.quiz.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.stream.Collectors;

/**
 * The heart of the real-time multiplayer system.
 *
 * Persistent state (rooms, players, scores) lives in the database via JPA.
 * Ephemeral, high-frequency game state (whose question is currently open,
 * who has already answered it, the auto-advance timer) lives in memory in
 * {@link RoomRuntime}, keyed by room code. This split keeps the hot path
 * (answer submission) fast while still giving durable results afterward.
 *
 * NOTE: this in-memory runtime map assumes a single application instance.
 * For horizontal scaling, back it with Redis (or a Spring @SessionScope /
 * distributed map) and switch the WebSocket broker to STOMP-over-RabbitMQ
 * or Redis pub/sub so broadcasts fan out across instances.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GameEngineService {

    private static final long INTER_QUESTION_DELAY_MS = 3000; // pause to show correct answer + leaderboard

    /**
     * Delay between QUIZ_STARTED and the first question broadcast. Necessary
     * because starting the quiz sends players/host from host.html/waiting.html
     * to play.html, which opens a brand-new WebSocket connection — if the
     * first question were pushed immediately (as later questions are, to an
     * already-connected page), it would race that navigation and broadcast to
     * a room nobody has subscribed to yet. STOMP does not replay missed
     * messages, so that question would simply never be seen.
     */
    private static final long QUIZ_START_DELAY_MS = 4000;

    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final PlayerRepository playerRepository;
    private final QuestionRepository questionRepository;
    private final PlayerAnswerRepository playerAnswerRepository;
    private final RoomCodeGenerator roomCodeGenerator;
    private final ScoringService scoringService;
    private final SimpMessagingTemplate messagingTemplate;
    private final ThreadPoolTaskScheduler taskScheduler;

    /** In-memory runtime state, one per active room. */
    private final Map<String, RoomRuntime> runtimes = new ConcurrentHashMap<>();

    // ---------------------------------------------------------------
    // Room lifecycle
    // ---------------------------------------------------------------

    @Transactional
    public CreateRoomResponse createRoom(Long quizId, String hostName, Long hostUserId) {
        List<Question> questions = questionRepository.findByQuizIdOrderByQuestionOrderAsc(quizId);
        if (questions.isEmpty()) {
            throw new ResourceNotFoundException("Quiz has no questions or does not exist: " + quizId);
        }
        Quiz quiz = questions.get(0).getQuiz();

        User hostUser = hostUserId != null
                ? userRepository.findById(hostUserId).orElseThrow(() -> new ResourceNotFoundException("User not found: " + hostUserId))
                : null;
        if (hostUser != null && hostUser.getRole() != UserRole.HOST) {
            throw new ForbiddenActionException("Only accounts registered as Host can create a room.");
        }

        String code;
        do {
            code = roomCodeGenerator.generate();
        } while (roomRepository.existsByCode(code));

        Room room = Room.builder()
                .code(code)
                .quiz(quiz)
                .hostName(hostName)
                .hostUser(hostUser)
                .status(RoomStatus.WAITING)
                .currentQuestionIndex(-1)
                .build();
        roomRepository.save(room);

        runtimes.put(code, new RoomRuntime());

        return new CreateRoomResponse(code, quiz.getTitle(), questions.size());
    }

    @Transactional
    public JoinRoomResponse joinRoom(String code, String nickname, Long userId) {
        Room room = getRoomOrThrow(code);
        if (room.getStatus() == RoomStatus.FINISHED) {
            throw new InvalidRoomStateException("This quiz has already finished.");
        }

        User user = userId != null
                ? userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId))
                : null;

        // Registered users resume their existing Player row for this room (by
        // userId) so refreshing/rejoining preserves their score. Anonymous
        // guests always get a brand-new Player row — nicknames are never used
        // to match identity, since two different people can pick the same name.
        Player player = (user != null)
                ? playerRepository.findByRoomIdAndUserId(room.getId(), user.getId())
                        .orElseGet(() -> playerRepository.save(Player.builder().room(room).nickname(nickname).user(user).score(0).build()))
                : playerRepository.save(Player.builder().room(room).nickname(nickname).user(null).score(0).build());

        List<PlayerInfoDTO> currentPlayers = playerRepository.findByRoomIdOrderByScoreDesc(room.getId())
                .stream().map(p -> new PlayerInfoDTO(p.getId(), p.getNickname())).collect(Collectors.toList());

        broadcastRoomState(code, "PLAYER_JOINED", nickname + " joined the room", currentPlayers);

        return new JoinRoomResponse(player.getId(), code, room.getQuiz().getTitle(),
                room.getStatus().name(), currentPlayers);
    }

    @Transactional
    public void startQuiz(String code) {
        Room room = getRoomOrThrow(code);
        if (room.getStatus() != RoomStatus.WAITING) {
            throw new InvalidRoomStateException("Quiz already started or finished for room " + code);
        }
        room.setStatus(RoomStatus.IN_PROGRESS);
        room.setCurrentQuestionIndex(0);
        roomRepository.save(room);

        broadcastRoomState(code, "QUIZ_STARTED", "The quiz has started!", null);
        taskScheduler.schedule(() -> pushQuestion(code, 0),
                Instant.now().plusMillis(QUIZ_START_DELAY_MS));
    }

    // ---------------------------------------------------------------
    // Question flow
    // ---------------------------------------------------------------

    private void pushQuestion(String code, int index) {
        Room room = getRoomOrThrow(code);
        List<Question> questions = questionRepository.findByQuizIdOrderByQuestionOrderAsc(room.getQuiz().getId());

        if (index >= questions.size()) {
            finishQuiz(code);
            return;
        }

        Question q = questions.get(index);
        RoomRuntime runtime = runtimes.computeIfAbsent(code, c -> new RoomRuntime());
        runtime.reset(q.getId(), Instant.now().toEpochMilli());

        QuestionBroadcastDTO dto = new QuestionBroadcastDTO(
                q.getId(), index + 1, questions.size(), q.getText(), q.optionsArray(),
                q.getTimeLimitSeconds(), runtime.getQuestionStartEpochMs());

        messagingTemplate.convertAndSend("/topic/room/" + code + "/question", dto);
        log.info("Room {} - broadcast question {}/{}", code, index + 1, questions.size());

        ScheduledFuture<?> future = taskScheduler.schedule(
                () -> closeQuestion(code, index),
                Instant.now().plusMillis(q.getTimeLimitSeconds() * 1000L));
        runtime.setCloseFuture(future);
    }

    private synchronized void closeQuestion(String code, int index) {
        RoomRuntime runtime = runtimes.get(code);
        if (runtime == null || runtime.isClosed()) return; // already closed by early-finish path
        runtime.markClosed();

        Room room = getRoomOrThrow(code);
        List<Question> questions = questionRepository.findByQuizIdOrderByQuestionOrderAsc(room.getQuiz().getId());
        Question q = questions.get(index);

        long totalResponses = playerAnswerRepository.countByQuestionId(q.getId());
        messagingTemplate.convertAndSend("/topic/room/" + code + "/question-closed",
                new QuestionClosedDTO(q.getId(), q.getCorrectOption(), totalResponses));

        broadcastLeaderboard(code);

        room.setCurrentQuestionIndex(index + 1);
        roomRepository.save(room);

        taskScheduler.schedule(() -> pushQuestion(code, index + 1),
                Instant.now().plusMillis(INTER_QUESTION_DELAY_MS));
    }

    @Transactional
    public void finishQuiz(String code) {
        Room room = getRoomOrThrow(code);
        room.setStatus(RoomStatus.FINISHED);
        roomRepository.save(room);

        List<LeaderboardEntryDTO> finalBoard = buildLeaderboard(room.getId());
        broadcastRoomState(code, "QUIZ_FINISHED", "The quiz has finished! Final results below.", finalBoard);

        RoomRuntime runtime = runtimes.remove(code);
        if (runtime != null) runtime.cancel();
        log.info("Room {} finished. Final leaderboard: {}", code, finalBoard);
    }

    // ---------------------------------------------------------------
    // Answer submission (the hot path)
    // ---------------------------------------------------------------

    @Transactional
    public void submitAnswer(String code, SubmitAnswerRequest req) {
        Room room = getRoomOrThrow(code);
        if (room.getStatus() != RoomStatus.IN_PROGRESS) {
            throw new InvalidRoomStateException("Room is not currently in progress.");
        }

        RoomRuntime runtime = runtimes.get(code);
        if (runtime == null || runtime.isClosed() || !Objects.equals(runtime.getActiveQuestionId(), req.getQuestionId())) {
            throw new InvalidRoomStateException("This question is no longer accepting answers.");
        }

        // Prevent double-answering the same question (idempotent guard, race-safe)
        if (!runtime.markAnswered(req.getPlayerId())) {
            throw new InvalidRoomStateException("You already answered this question.");
        }

        Player player = playerRepository.findById(req.getPlayerId())
                .orElseThrow(() -> new ResourceNotFoundException("Player not found: " + req.getPlayerId()));
        Question question = questionRepository.findById(req.getQuestionId())
                .orElseThrow(() -> new ResourceNotFoundException("Question not found: " + req.getQuestionId()));

        long serverResponseTimeMs = Instant.now().toEpochMilli() - runtime.getQuestionStartEpochMs();
        boolean correct = req.getSelectedOption() == question.getCorrectOption();
        int pointsAwarded = scoringService.calculatePoints(question, correct, serverResponseTimeMs);

        PlayerAnswer answer = PlayerAnswer.builder()
                .player(player).question(question)
                .selectedOption(req.getSelectedOption())
                .correct(correct).pointsAwarded(pointsAwarded)
                .responseTimeMs(serverResponseTimeMs)
                .build();
        playerAnswerRepository.save(answer);

        player.setScore(player.getScore() + pointsAwarded);
        playerRepository.save(player);

        // Private ack to the answering player only
        messagingTemplate.convertAndSendToUser(
                req.getPlayerId().toString(),
                "/queue/answer-result",
                new AnswerResultDTO(correct, pointsAwarded, player.getScore(), -1) // hide correct answer until closed
        );

        broadcastLeaderboard(code);
    }

    // ---------------------------------------------------------------
    // Leaderboard
    // ---------------------------------------------------------------

    public List<LeaderboardEntryDTO> buildLeaderboard(Long roomId) {
        List<Player> players = playerRepository.findByRoomIdOrderByScoreDesc(roomId);
        List<LeaderboardEntryDTO> board = new ArrayList<>();
        int rank = 1;
        for (Player p : players) {
            board.add(new LeaderboardEntryDTO(p.getId(), p.getNickname(), p.getScore(), rank++));
        }
        return board;
    }

    /** On-demand leaderboard fetch by room code, for pages loading after the live broadcast already happened. */
    @Transactional(readOnly = true)
    public RoomSummaryDTO getRoomSummary(String code) {
        Room room = getRoomOrThrow(code);
        return new RoomSummaryDTO(room.getCode(), room.getQuiz().getTitle(), room.getStatus().name(),
                buildLeaderboard(room.getId()));
    }

    /**
     * Current player roster in join order, fetched on demand. Needed because
     * the live PLAYER_JOINED broadcast only reaches players already connected
     * at the moment someone else joins — a player who just joined and hasn't
     * seen anyone else join yet would otherwise see an empty waiting room
     * until a subsequent join fires a broadcast they happen to catch.
     */
    @Transactional(readOnly = true)
    public List<PlayerInfoDTO> getPlayerList(String code) {
        Room room = getRoomOrThrow(code);
        return playerRepository.findByRoomIdOrderByJoinedAtAsc(room.getId())
                .stream().map(p -> new PlayerInfoDTO(p.getId(), p.getNickname())).collect(Collectors.toList());
    }

    private void broadcastLeaderboard(String code) {
        Room room = getRoomOrThrow(code);
        messagingTemplate.convertAndSend("/topic/room/" + code + "/leaderboard", buildLeaderboard(room.getId()));
    }

    private void broadcastRoomState(String code, String event, String message, Object payload) {
        messagingTemplate.convertAndSend("/topic/room/" + code + "/state",
                new RoomStateDTO(event, message, payload));
    }

    private Room getRoomOrThrow(String code) {
        return roomRepository.findByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found: " + code));
    }

    // ---------------------------------------------------------------
    // Ephemeral per-room runtime state
    // ---------------------------------------------------------------

    private static class RoomRuntime {
        private volatile Long activeQuestionId;
        private volatile long questionStartEpochMs;
        private volatile boolean closed = true;
        private ScheduledFuture<?> closeFuture;
        private final Set<Long> answeredPlayerIds = ConcurrentHashMap.newKeySet();

        synchronized void reset(Long questionId, long startEpochMs) {
            this.activeQuestionId = questionId;
            this.questionStartEpochMs = startEpochMs;
            this.closed = false;
            this.answeredPlayerIds.clear();
        }

        synchronized void markClosed() {
            this.closed = true;
        }

        boolean markAnswered(Long playerId) {
            return answeredPlayerIds.add(playerId); // false if already present
        }

        void setCloseFuture(ScheduledFuture<?> f) {
            this.closeFuture = f;
        }

        void cancel() {
            if (closeFuture != null) closeFuture.cancel(false);
        }

        Long getActiveQuestionId() { return activeQuestionId; }
        long getQuestionStartEpochMs() { return questionStartEpochMs; }
        boolean isClosed() { return closed; }
    }
}
