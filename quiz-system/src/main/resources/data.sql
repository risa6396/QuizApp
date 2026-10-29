-- Idempotent demo quiz seed (MERGE = upsert), safe to run on every startup
-- even though the DB now persists to disk between runs.
-- public_quiz is included explicitly here (rather than left to a default)
-- because it backs a Java primitive `boolean`, which Hibernate creates as a
-- NOT NULL column on a fresh database. Omitting it here would make this
-- very INSERT fail on a brand-new install with a NOT NULL violation.
MERGE INTO quiz (id, title, description, created_at, public_quiz) VALUES
  (1, 'General Knowledge Sprint', 'A quick 5-question warm-up quiz', CURRENT_TIMESTAMP, FALSE);

MERGE INTO question (id, quiz_id, text, option_a, option_b, option_c, option_d, correct_option, points, time_limit_seconds, question_order) VALUES
  (1, 1, 'What is the capital of France?', 'Berlin', 'Madrid', 'Paris', 'Rome', 2, 100, 20, 0),
  (2, 1, 'Which planet is known as the Red Planet?', 'Venus', 'Mars', 'Jupiter', 'Saturn', 1, 100, 20, 1),
  (3, 1, 'What is 12 x 8?', '96', '106', '86', '92', 0, 100, 15, 2),
  (4, 1, 'Who wrote "Romeo and Juliet"?', 'Charles Dickens', 'William Shakespeare', 'Mark Twain', 'Leo Tolstoy', 1, 100, 20, 3),
  (5, 1, 'What is the largest ocean on Earth?', 'Atlantic', 'Indian', 'Arctic', 'Pacific', 3, 100, 20, 4);

-- IMPORTANT: quiz.public_quiz is a Java `boolean` (primitive), which can
-- never hold null — but ddl-auto:update only ADDS newly-introduced columns
-- to an already-existing table, it doesn't backfill a value into rows that
-- predate the column. Any quiz row created before the public/private
-- feature existed has public_quiz = NULL, and Hibernate throws a
-- PropertyAccessException the instant it tries to hydrate that row into the
-- entity. This backfill runs on every startup (harmless once there's
-- nothing left to fix) so old rows get a real value instead of NULL.
UPDATE quiz SET public_quiz = FALSE WHERE public_quiz IS NULL;

-- Same category of issue, defensively: any User row created before the
-- role column existed (via the old passwordless quick-join flow, since
-- replaced by real register/login) would have role = NULL. UserRole is an
-- object reference, not a primitive, so this wouldn't crash on load like
-- the boolean case above — but a null role would silently fail the HOST
-- check in GameEngineService.createRoom and show "null" in the UI. Those
-- old accounts have no password hash anyway (so they can no longer log in
-- through /api/auth/login), but this keeps the data itself clean.
UPDATE app_user SET role = 'PLAYER' WHERE role IS NULL;
