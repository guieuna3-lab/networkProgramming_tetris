package tetris.server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.BufferedWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import tetris.common.BoardCodec;
import tetris.common.Protocol;

/**
 * 클라이언트 한 명을 전담하는 스레드.
 *
 * readLine()은 메시지가 올 때까지 멈춰 있으므로(블로킹),
 * 클라이언트마다 스레드를 따로 두어야 한 명이 조용해도 다른 사람의 메시지를 처리할 수 있다.
 */
public class ClientHandler extends Thread {

    private final GameServer server;
    private final Socket socket;
    private final BlockingQueue<String> outgoing = new ArrayBlockingQueue<>(256);

    private int playerId;
    private String playerName;
    private GameRoom room;

    public ClientHandler(GameServer server, Socket socket) {
        this.server = server;
        this.socket = socket;
    }

    @Override
    public void run() {
        Thread writer = new Thread(this::writeLoop, "room-writer-" + socket.getPort());
        writer.start();
        try {
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

            String line;
            while (!socket.isClosed() && (line = in.readLine()) != null) {
                handle(line);
            }
            // readLine()이 null이면 상대가 정상적으로 연결을 닫은 것이다.
            GameServer.log("연결 종료: " + who());
        } catch (IOException e) {
            GameServer.log("연결 끊김: " + who());
        } finally {
            closeSocket();
            writer.interrupt();
            server.leave(this);
        }
    }

    // 방 잠금 안에서는 큐에 넣기만 한다. 송신 실패 시 소켓을 닫아 수신 쪽 finally에서 정리한다.
    private void writeLoop() {
        try {
            BufferedWriter out = new BufferedWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            while (!socket.isClosed()) {
                String message = outgoing.take();
                out.write(message);
                out.newLine();
                out.flush();
            }
        } catch (IOException e) {
            closeSocket();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void closeSocket() {
        try { socket.close(); } catch (IOException ignored) { }
    }

    /** 받은 한 줄("/종류 값1 값2 …")을 종류에 따라 처리한다. */
    private void handle(String line) {
        String[] parts = line.split(" ", 2);
        String type = parts[0];
        String rest = parts.length > 1 ? parts[1] : "";

        // 입장 전에는 /JOIN만 받는다.
        if (room == null && !type.equals("/JOIN")) {
            send("/ERROR 입장전");
            return;
        }

        switch (type) {
            case "/JOIN" -> handleJoin(rest);
            case "/BOARD" -> handleBoard(rest);
            case "/ATTACK" -> {
                try {
                    var attack = Protocol.parseAttack(rest);
                    if (attack.playerId() == playerId) room.relay(this, line);
                } catch (IllegalArgumentException e) {
                    GameServer.log("잘못된 ATTACK 무시 (" + who() + ")");
                }
            }
            case "/CHAT" -> {
                String[] fields = rest.split(" ", 2);
                if (fields.length == 2 && playerName.equals(fields[0]) && !fields[1].isBlank()) {
                    room.relay(this, Protocol.chatLine(playerName, fields[1]));
                }
            }
            case "/GAMEOVER" -> {
                try {
                    if (BoardCodec.number(rest) == playerId) room.gameOver(this);
                } catch (IllegalArgumentException e) {
                    GameServer.log("잘못된 GAMEOVER 무시 (" + who() + ")");
                }
            }
            case "/REMATCH" -> {
                if (parts.length == 1) room.rematch(this);
            }
            default -> GameServer.log("알 수 없는 메시지 (" + who() + "): " + type);
        }
    }

    private void handleJoin(String name) {
        if (room != null) {
            return; // 이미 입장했으면 무시
        }
        String reason = server.join(this, name);
        if (reason != null) {
            send("/JOIN_FAIL " + reason);
        }
    }

    private void handleBoard(String body) {
        try {
            var message = BoardCodec.parse(body);
            if (message.playerId() != playerId) {
                GameServer.log("ID 불일치 무시: 실제=" + playerId + ", 수신=" + message.playerId());
                return;
            }
            room.relay(this, "/BOARD " + playerId + " " + message.score() + " " + message.cells());
        } catch (IllegalArgumentException e) {
            GameServer.log("잘못된 BOARD 무시 (" + who() + "): " + e.getMessage());
        }
    }

    public void send(String message) {
        // 상대가 계속 읽지 않아 큐가 가득 차면 불완전한 상태로 경기를 이어가지 않는다.
        if (!outgoing.offer(message)) closeSocket();
    }

    /** 로그에 표시할 이름. 입장 전이면 주소를 쓴다. */
    private String who() {
        return playerName != null ? playerName : String.valueOf(socket.getRemoteSocketAddress());
    }

    public int getPlayerId() {
        return playerId;
    }

    public void setPlayerId(int playerId) {
        this.playerId = playerId;
    }

    public String getPlayerName() {
        return playerName;
    }

    public void setPlayerName(String playerName) {
        this.playerName = playerName;
    }

    public GameRoom getRoom() {
        return room;
    }

    public void setRoom(GameRoom room) {
        this.room = room;
    }
}
