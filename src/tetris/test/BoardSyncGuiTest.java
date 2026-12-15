package tetris.test;

import java.awt.event.ActionEvent;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.*;
import tetris.game.*;
import tetris.ui.*;

/** Real Swing frames and sockets, controlled on EDT for repeatable lock scenarios. */
public class BoardSyncGuiTest {
    static Object field(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true); return field.get(target);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    static void check(boolean ok, String reason) { if (!ok) throw new AssertionError(reason); }
    static void await(java.util.function.BooleanSupplier condition) throws Exception {
        long end = System.nanoTime() + 8_000_000_000L;
        while (true) {
            AtomicBoolean done = new AtomicBoolean();
            SwingUtilities.invokeAndWait(() -> done.set(condition.getAsBoolean()));
            if (done.get()) return;
            if (System.nanoTime() > end) throw new AssertionError("GUI timeout");
            Thread.sleep(20);
        }
    }
    static Board board(GameFrame f, String name) { return (Board) field(f, name); }
    static boolean playing(GameFrame f) {
        return field(f, "phase").toString().equals("PLAYING") && timer(f).isRunning();
    }
    static Timer timer(GameFrame f) { return (Timer) field(f, "timer"); }
    static void setupLine(Board board) {
        board.reset();
        Arrays.fill(board.getCells()[19], 8);
        for (int c = 3; c < 7; c++) board.getCells()[19][c] = 0;
        board.getCells()[18][0] = 8;
        check(board.spawn(new Piece(1)), "spawn I");
    }
    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            try (TestServer server = new TestServer("board-gui")) {
                run(server.port);
            }
        } else run(Integer.parseInt(args[0]));
    }

    static void run(int port) throws Exception {
        GameFrame[] frames = new GameFrame[2];
        try {
            SwingUtilities.invokeAndWait(() -> {
                frames[0] = new GameFrame(); frames[0].setVisible(true);
                frames[0].connect("127.0.0.1", port, "gui-alpha");
            });
            GameFrame a = frames[0];
            await(() -> (int) field(a, "playerId") > 0);
            SwingUtilities.invokeAndWait(() -> {
                check(!timer(a).isRunning() && board(a, "myBoard").getCurrentPiece() == null, "wait before START");
                a.getRootPane().getActionMap().get("hardDrop").actionPerformed(new ActionEvent(a, 0, "test"));
                check(board(a, "myBoard").encode().equals("0".repeat(200)), "input disabled before START");
                frames[1] = new GameFrame(); frames[1].setVisible(true);
                frames[1].connect("127.0.0.1", port, "gui-beta");
            });
            GameFrame b = frames[1];
            await(() -> playing(a) && playing(b));
            System.out.println("PASS GUI: first player waits, input disabled, second JOIN starts both frames");
            SwingUtilities.invokeAndWait(() -> {
                timer(a).stop(); timer(b).stop();
                setupLine(board(a, "myBoard"));
                timer(a).start();
                a.getRootPane().getActionMap().get("hardDrop").actionPerformed(new ActionEvent(a, 0, "test"));
                timer(a).stop();
                check(board(a, "myBoard").getScore() == 100, "Space scores once");
            });
            await(() -> ((JLabel) field(b, "opponentScoreLabel")).getText().endsWith("100"));
            SwingUtilities.invokeAndWait(() -> {
                check(board(a, "myBoard").encode().equals(board(b, "opponentBoard").encode()), "Space board sync");
                check(board(b, "opponentBoard").getCurrentPiece() == null, "no opponent falling piece");
                setupLine(board(b, "myBoard"));
                while (board(b, "myBoard").move(0, 1)) { }
                // Let the real Swing Timer tick with the piece already on the floor.
                timer(b).start();
            });
            await(() -> ((JLabel) field(a, "opponentScoreLabel")).getText().endsWith("100"));
            SwingUtilities.invokeAndWait(() -> {
                timer(b).stop();
                check(board(b, "myBoard").getScore() == 100, "Timer scores once");
                check(board(b, "myBoard").encode().equals(board(a, "opponentBoard").encode()), "Timer board sync");
                java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(240, 480, java.awt.image.BufferedImage.TYPE_INT_RGB);
                var graphics = image.createGraphics();
                try { ((BoardView) field(a, "opponentView")).paint(graphics); }
                finally { graphics.dispose(); }
            });
            System.out.println("PASS GUI: Space and Timer callbacks synchronize fixed cells and score=100; value 8 renders");
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                for (GameFrame frame : frames) if (frame != null) frame.dispose();
            });
        }
        long end = System.nanoTime() + 3_000_000_000L;
        while (Thread.getAllStackTraces().keySet().stream().anyMatch(t -> t.isAlive() && t.getName().startsWith("tetris-"))) {
            if (System.nanoTime() > end) throw new AssertionError("client threads leaked");
            Thread.sleep(20);
        }
        System.out.println("PASS GUI: closing windows stops client reader/writer/connect threads");
    }
}
