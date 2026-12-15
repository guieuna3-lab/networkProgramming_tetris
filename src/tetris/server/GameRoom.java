package tetris.server;

import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

import tetris.common.Protocol;

/**
 * 2인 게임방. 두 명이 모이면 게임을 시작한다.
 */
public class GameRoom {

    private final int id;
    private final List<ClientHandler> players = new ArrayList<>();
    private enum State { WAITING, PLAYING, FINISHED }
    private State state = State.WAITING;
    private final Set<ClientHandler> rematchWanted = new HashSet<>();

    public GameRoom(int id) {
        this.id = id;
    }

    /** 플레이어를 방에 넣는다. 2명이 되면 바로 게임을 시작한다. */
    public synchronized void add(ClientHandler c) {
        players.add(c);
        c.setRoom(this);
        if (isFull()) {
            startGame();
        }
    }

    /** 퇴장과 승패는 별개다. 새 상대에게 이전 판의 동의가 넘어가지 않게 한다. */
    public synchronized void leave(ClientHandler c) {
        if (!players.remove(c)) return;
        state = State.WAITING;
        rematchWanted.clear();
        if (!players.isEmpty()) players.get(0).send("/OPP_LEFT " + c.getPlayerName());
        GameServer.log("게임방 " + id + ": " + c.getPlayerName() + " 퇴장, 남은 인원 " + players.size());
    }

    /** 두 사람에게 각각 상대 닉네임을 담아 "/START 상대닉네임"을 보낸다. */
    private void startGame() {
        state = State.PLAYING;
        rematchWanted.clear();
        ClientHandler a = players.get(0);
        ClientHandler b = players.get(1);
        a.send("/START " + b.getPlayerName());
        b.send("/START " + a.getPlayerName());
        GameServer.log("게임방 " + id + " 게임 시작: " + a.getPlayerName() + " vs " + b.getPlayerName());
    }

    public synchronized boolean isFull() {
        return players.size() >= Protocol.MAX_PLAYERS;
    }

    private ClientHandler opponent(ClientHandler sender) {
        if (players.size() != 2) return null;
        if (players.get(0) == sender) return players.get(1);
        if (players.get(1) == sender) return players.get(0);
        return null;
    }

    public synchronized void relay(ClientHandler sender, String message) {
        ClientHandler other = opponent(sender);
        if (other == null) return;
        if (state == State.PLAYING || message.startsWith("/CHAT ")) other.send(message);
    }

    // 상태 변경과 양쪽 송신 큐 등록을 한 번에 끝내야 동시 신고에도 결과가 하나다.
    public synchronized void gameOver(ClientHandler loser) {
        ClientHandler winner = opponent(loser);
        if (state != State.PLAYING || winner == null) return;
        state = State.FINISHED;
        String result = "/RESULT " + winner.getPlayerId();
        GameServer.log("게임방 " + id + " 최초 GAMEOVER " + loser.getPlayerId() + " -> " + result);
        loser.send(result);
        winner.send(result);
    }

    public synchronized void rematch(ClientHandler sender) {
        ClientHandler other = opponent(sender);
        if (state != State.FINISHED || other == null || !rematchWanted.add(sender)) return;
        if (rematchWanted.contains(other)) startGame();
        else other.send("/REMATCH " + sender.getPlayerName());
    }

    public synchronized int size() {
        return players.size();
    }

    public int getId() {
        return id;
    }
}
