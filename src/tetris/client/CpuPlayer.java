package tetris.client;

import java.io.IOException;
import java.util.Random;
import java.util.concurrent.*;
import tetris.common.*;
import tetris.game.*;

/** 일반 클라이언트와 같은 TCP 연결과 Board를 사용하는 연습 상대. */
public final class CpuPlayer implements AutoCloseable {
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "tetris-cpu");
        thread.setDaemon(true);
        return thread;
    });
    private final Board board = new Board();
    private final PieceQueue queue = new PieceQueue();
    private final Random random = new Random();
    private final GameClient client = new GameClient(this::receive, reason -> close());
    private final boolean fast;
    private ScheduledFuture<?> task;
    private int id;
    private String nickname;

    public CpuPlayer(boolean fast) { this.fast = fast; }

    public void connect(int port, String nickname) throws IOException {
        this.nickname = nickname;
        client.connect("127.0.0.1", port);
        client.send("/JOIN " + nickname);
    }

    private void receive(String line) {
        try {
            worker.execute(() -> {
                String[] command = line.split(" ", 2);
                switch (command[0]) {
                    case "/JOIN_OK" -> id = BoardCodec.number(command[1]);
                    case "/START" -> {
                        cancel();
                        board.reset();
                        queue.reset();
                        board.spawn(queue.next());
                        task = worker.scheduleWithFixedDelay(this::drop, 3100,
                                fast ? 1110 : 1850, TimeUnit.MILLISECONDS);
                    }
                    case "/ATTACK" -> {
                        if (task != null) board.receiveAttack(Protocol.parseAttack(command[1]).lines());
                    }
                    case "/RESULT" -> {
                        cancel();
                        client.send(Protocol.chatLine(nickname, "GG!"));
                    }
                    case "/REMATCH" -> client.send("/REMATCH");
                    case "/OPP_LEFT" -> cancel();
                    default -> { }
                }
            });
        } catch (RejectedExecutionException ignored) {
            // 창을 닫은 직후 도착한 마지막 메시지
        }
    }

    private void cancel() {
        if (task != null) task.cancel(false);
        task = null;
    }

    private record Move(int turns, int column, double cost) { }

    private static boolean place(Board board, int turns, int column) {
        for (int i=0; i<turns; i++) if (!board.rotate()) return false;
        while (board.getPieceX() != column) {
            if (!board.move(Integer.signum(column - board.getPieceX()), 0)) return false;
        }
        return true;
    }

    // 실제 이동 가능한 후보만 조사하고 높이, 빈 구멍, 인접 열의 높이 차를 줄인다.
    private Move choose() {
        Board trial = new Board();
        Move best = new Move(0, board.getPieceX(), Double.POSITIVE_INFINITY);
        for (int turns=0; turns<4; turns++) {
            for (int col=0; col<10; col++) {
                for (int r=0; r<20; r++) {
                    System.arraycopy(board.getCells()[r], 0, trial.getCells()[r], 0, 10);
                }
                if (!trial.spawn(board.getCurrentPiece()) || !place(trial, turns, col)) continue;
                int removed = trial.hardDrop();
                int previous = 0;
                double cost = -removed*removed*2.8 + random.nextDouble()*(fast ? 1 : 9);
                for (int c=0; c<10; c++) {
                    int height = 0;
                    for (int r=0; r<20; r++) {
                        if (trial.getCells()[r][c] != 0) {
                            if (height == 0) height = 20-r;
                        } else if (height > 0) cost += 5.5;
                    }
                    cost += height*.55 + (c==0 ? 0 : Math.abs(height-previous)*.44);
                    previous = height;
                }
                if (cost < best.cost) best = new Move(turns,col,cost);
            }
        }
        return best;
    }

    private void drop() {
        Move move = choose();
        place(board,move.turns,move.column);
        int attack = Board.attackFor(board.hardDrop());
        if (attack > 0) client.send("/ATTACK " + id + " " + attack);
        client.send("/BOARD " + id + " " + board.getScore() + " " + board.encode());
        if (board.isToppedOut() || !board.spawn(queue.next())) {
            cancel();
            client.send("/GAMEOVER " + id);
        }
    }

    @Override public void close() {
        client.close();
        worker.shutdownNow();
    }
}
