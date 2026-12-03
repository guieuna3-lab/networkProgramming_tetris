package tetris.test;

import tetris.client.GameClient;
import tetris.common.BoardCodec;
import tetris.game.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Explicit assertions; each socket is read only by GameClient's receiver. */
public class BoardSyncTest {
    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    static void reject(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("invalid input accepted");
    }
    static final class Peer implements AutoCloseable {
        final BlockingQueue<String> inbox = new LinkedBlockingQueue<>();
        final GameClient client = new GameClient(inbox::add, reason -> {});
        Peer(int port) throws Exception { client.connect("127.0.0.1", port); }
        void send(String line) { client.send(line); }
        String take() throws Exception {
            String line = inbox.poll(3, TimeUnit.SECONDS);
            check(line != null, "response timeout"); return line;
        }
        void expect(String text) throws Exception { check(text.equals(take()), "expected " + text); }
        int join(String name) throws Exception {
            send("/JOIN " + name);
            String line = take();
            check(line.startsWith("/JOIN_OK "), "JOIN_OK first: " + line);
            return Integer.parseInt(line.substring(9));
        }
        void quiet() throws Exception { check(inbox.poll(250, TimeUnit.MILLISECONDS) == null, "unexpected delivery"); }
        public void close() { client.close(); }
    }
    static void codec() {
        Board board = new Board();
        board.spawn(new Piece(1));
        check(board.encode().equals("0".repeat(200)), "falling piece excluded");
        for (int r = 0; r < 20; r++) for (int c = 0; c < 10; c++) board.getCells()[r][c] = (r * 10 + c) % 9;
        String text = board.encode();
        check(text.length() == 200 && Arrays.deepEquals(board.getCells(), Board.decode(text)), "round trip");
        int[][] copy = Board.decode(text); copy[0][0] = 8;
        check(board.getCells()[0][0] == 0 && Board.decode(text)[0][0] == 0, "independent decode");
        reject(() -> Board.decode(null));
        for (String bad : List.of("0".repeat(199), "0".repeat(201), "9".repeat(200), "x".repeat(200))) reject(() -> Board.decode(bad));
        reject(() -> BoardCodec.encode(null));
        reject(() -> BoardCodec.encode(new int[19][10]));
        reject(() -> BoardCodec.encode(new int[20][9]));
        int[][] bad = new int[20][10]; bad[1] = null;
        reject(() -> BoardCodec.encode(bad));
        board.getCells()[0][0] = -1; reject(board::encode);
        board.getCells()[0][0] = 9; reject(board::encode);
        System.out.println("PASS codec: 200 digits, round trip, independent arrays, falling piece excluded, invalid inputs");
    }
    public static void main(String[] args) throws Exception {
        codec();
        int port;
        try (ServerSocket reservation = new ServerSocket(0)) { port = reservation.getLocalPort(); }
        Files.createDirectories(Path.of("logs"));
        Process server = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
            "-cp", System.getProperty("java.class.path"), "tetris.server.ServerMain", "" + port)
            .redirectErrorStream(true).redirectOutput(Path.of("logs/week12-server.log").toFile()).start();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (true) {
                try (Socket probe = new Socket("127.0.0.1", port)) { break; }
                catch (java.io.IOException e) {
                    if (System.nanoTime() > deadline) throw e;
                    Thread.sleep(30);
                }
            }
            network(port);
            System.out.println("PASS all BOARD network assertions");
        } finally {
            server.destroy();
            if (!server.waitFor(3, TimeUnit.SECONDS)) server.destroyForcibly();
        }
    }
    static void network(int port) throws Exception {
        String cells = "0123456780".repeat(20);
        try (Peer a = new Peer(port); Peer b = new Peer(port); Peer c = new Peer(port); Peer d = new Peer(port)) {
            a.send("/BOARD 1 0 " + cells); a.expect("/ERROR \uC785\uC7A5\uC804");
            a.send("/JOIN bad name"); a.expect("/JOIN_FAIL \uB2C9\uB124\uC784\uD615\uC2DD\uC624\uB958");
            int id = a.join("alpha");
            a.send("/BOARD " + id + " 0 " + cells); a.quiet(); b.quiet();
            b.send("/JOIN alpha"); b.expect("/JOIN_FAIL \uB2C9\uB124\uC784\uC911\uBCF5");
            int bid = b.join("beta"); b.expect("/START alpha"); a.expect("/START beta");
            c.join("gamma"); d.join("delta"); c.expect("/START delta"); d.expect("/START gamma");
            String valid = "/BOARD " + id + " 300 " + cells;
            a.send(valid); b.expect(valid); a.quiet(); b.quiet(); c.quiet(); d.quiet();
            System.out.println("PASS exactly once, no echo, no other-room delivery; actual ID=" + id);
            a.send("/BOARD " + bid + " 300 " + cells); b.quiet();
            System.out.println("PASS forged ID not delivered");
            for (String body : List.of(id + " -1 " + cells, id + " 2147483648 " + cells,
                    id + " +1 " + cells, "x 0 " + cells, "2147483648 0 " + cells,
                    id + " 0", id + " 0 " + "0".repeat(199), id + " 0 " + "0".repeat(201),
                    id + " 0 " + "9".repeat(200), id + " 0 " + "x".repeat(200), id + " 0 " + cells + " extra")) {
                a.send("/BOARD " + body);
                a.send(valid); b.expect(valid); b.quiet();
            }
            a.quiet(); c.quiet(); d.quiet();
            b.send("/BOARD " + bid + " 2147483647 " + cells);
            a.expect("/BOARD " + bid + " 2147483647 " + cells);
            System.out.println("PASS malformed input recovery, reverse relay, max score, JOIN ordering and duplicate name");
            a.close();
            try (Peer replacement = new Peer(port)) {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                while (true) {
                    replacement.send("/JOIN alpha");
                    String reply = replacement.take();
                    if (reply.startsWith("/JOIN_OK ")) break;
                    check(reply.equals("/JOIN_FAIL \uB2C9\uB124\uC784\uC911\uBCF5") && System.nanoTime() < deadline, "name not released");
                    Thread.sleep(30);
                }
                replacement.expect("/START beta"); b.expect("/START alpha");
            }
            System.out.println("PASS name released after disconnect");
        }
    }
}
