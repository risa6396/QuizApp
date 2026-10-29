/**
 * Shared helpers for the multi-page quiz client.
 * Session identity (userId/username) and in-progress room/player info are
 * kept in sessionStorage so each page (index -> host/join -> play -> results)
 * can read what earlier pages set up, without a single-page app framework.
 */
const QuizApp = (() => {

  function getSession() {
    return {
      userId: sessionStorage.getItem('userId'),
      username: sessionStorage.getItem('username'),
      role: sessionStorage.getItem('role'),
      roomCode: sessionStorage.getItem('roomCode'),
      playerId: sessionStorage.getItem('playerId'),
      quizTitle: sessionStorage.getItem('quizTitle'),
      isHost: sessionStorage.getItem('isHost') === 'true'
    };
  }

  function logout() {
    sessionStorage.clear();
    window.location.href = 'index.html';
  }

  /** Where a freshly logged-in account should land by default. Not a hard restriction — nav links still work either way. */
  function landingPageFor(role) {
    return role === 'HOST' ? 'host.html' : 'join.html';
  }

  function setSession(partial) {
    Object.entries(partial).forEach(([k, v]) => {
      if (v === null || v === undefined) sessionStorage.removeItem(k);
      else sessionStorage.setItem(k, v);
    });
  }

  function requireUser(redirectTo = 'index.html') {
    const s = getSession();
    if (!s.userId) {
      window.location.href = redirectTo;
      return null;
    }
    return s;
  }

  async function api(path, method = 'GET', body) {
    const res = await fetch(path, {
      method,
      headers: body ? { 'Content-Type': 'application/json' } : {},
      body: body ? JSON.stringify(body) : undefined
    });
    if (!res.ok) {
      let msg = `Request failed (${res.status})`;
      try { const err = await res.json(); msg = err.error || JSON.stringify(err); } catch (_) {}
      throw new Error(msg);
    }
    const text = await res.text();
    return text ? JSON.parse(text) : null;
  }

  /**
   * Opens a STOMP-over-SockJS connection and subscribes to the standard set
   * of per-room topics. `handlers` may implement any of: onQuestion,
   * onQuestionClosed, onLeaderboard, onRoomState, onAnswerResult, onError.
   */
  function connectRoom(roomCode, playerId, handlers) {
    const socket = new SockJS('/ws');
    const client = Stomp.over(socket);
    client.debug = null;

    client.connect({}, () => {
      client.subscribe(`/topic/room/${roomCode}/question`, m => handlers.onQuestion && handlers.onQuestion(JSON.parse(m.body)));
      client.subscribe(`/topic/room/${roomCode}/question-closed`, m => handlers.onQuestionClosed && handlers.onQuestionClosed(JSON.parse(m.body)));
      client.subscribe(`/topic/room/${roomCode}/leaderboard`, m => handlers.onLeaderboard && handlers.onLeaderboard(JSON.parse(m.body)));
      client.subscribe(`/topic/room/${roomCode}/state`, m => handlers.onRoomState && handlers.onRoomState(JSON.parse(m.body)));
      if (playerId) {
        client.subscribe(`/user/queue/answer-result`, m => handlers.onAnswerResult && handlers.onAnswerResult(JSON.parse(m.body)));
        client.subscribe(`/user/queue/errors`, m => handlers.onError && handlers.onError(m.body));
      }
      handlers.onConnected && handlers.onConnected();
    }, () => {
      handlers.onError && handlers.onError('WebSocket connection lost. Try refreshing the page.');
    });

    return client;
  }

  function submitAnswer(client, roomCode, payload) {
    client.send(`/app/room/${roomCode}/answer`, {}, JSON.stringify(payload));
  }

  function logTo(elementId, msg) {
    const el = document.getElementById(elementId);
    if (!el) return;
    const time = new Date().toLocaleTimeString();
    el.textContent = `[${time}] ${msg}\n` + el.textContent;
  }

  return { getSession, setSession, requireUser, logout, landingPageFor, api, connectRoom, submitAnswer, logTo };
})();
