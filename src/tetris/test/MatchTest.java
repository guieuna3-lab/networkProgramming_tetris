package tetris.test;

import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import tetris.client.GameClient;
import tetris.test.BoardSyncTest.Peer;
import static tetris.test.BoardSyncTest.check;

public class MatchTest {
    public static void main(String[] args) throws Exception {
        try (TestServer server = new TestServer("match");
             Peer a = new Peer(server.port); Peer b = new Peer(server.port)) {
            a.send("/REMATCH"); a.expect("/ERROR 입장전");
            int id = a.join("현빈");
            a.send("/GAMEOVER " + id); a.send("/REMATCH"); a.quiet();
            int bid = b.join("수민");
            a.expect("/START 수민"); b.expect("/START 현빈");
            a.send("/REMATCH");
            for (String bad : List.of("", "0", "-1", "abc", "1 2", "2147483648", "" + bid)) {
                a.send("/GAMEOVER " + bad);
            }
            a.send("/ATTACK " + id + " 1");
            b.expect("/ATTACK " + id + " 1");
            a.send("/GAMEOVER " + id);
            a.expect("/RESULT " + bid); b.expect("/RESULT " + bid);
            b.send("/GAMEOVER " + bid);
            a.send("/BOARD " + id + " 100 " + "0".repeat(200));
            a.send("/ATTACK " + id + " 4");
            a.send("/CHAT 현빈 수고했어!");
            b.expect("/CHAT 현빈 수고했어!");
            a.quiet(); b.quiet();
            System.out.println("PASS round 1: invalid IDs ignored, result once, only chat after finish");

            for (int round = 2; round <= 3; round++) {
                a.send("/REMATCH 현빈");
                a.send("/REMATCH"); a.send("/REMATCH");
                b.expect("/REMATCH 현빈"); b.quiet(); a.quiet();
                b.send("/REMATCH");
                a.expect("/START 수민"); b.expect("/START 현빈");
                CyclicBarrier start = new CyclicBarrier(2);
                var first = CompletableFuture.runAsync(() -> lose(start, a, id));
                var second = CompletableFuture.runAsync(() -> lose(start, b, bid));
                CompletableFuture.allOf(first, second).get(3, TimeUnit.SECONDS);
                String result = a.take();
                check(result.equals("/RESULT " + id) || result.equals("/RESULT " + bid), "winner");
                b.expect(result); a.quiet(); b.quiet();
                System.out.println("PASS round " + round + ": simultaneous GAMEOVER, both received once " + result);
            }

            a.send("/REMATCH"); b.expect("/REMATCH 현빈");
            b.close(); a.expect("/OPP_LEFT 수민");
            a.send("/REMATCH"); a.quiet();
            try (Peer c = new Peer(server.port)) {
                int replacement = c.join("수민");
                check(replacement != bid, "new identity");
                a.expect("/START 수민"); c.expect("/START 현빈");
                c.send("/GAMEOVER " + replacement);
                c.expect("/RESULT " + id); a.expect("/RESULT " + id);
                c.send("/REMATCH"); a.expect("/REMATCH 수민");
                a.quiet(); c.quiet();
                a.close(); c.expect("/OPP_LEFT 현빈"); c.quiet();
            }
            System.out.println("PASS replacement and nickname reuse, no stale votes or automatic win");
        }
        disconnectOnce();
    }

    private static void lose(CyclicBarrier start, Peer peer, int id) {
        try {
            start.await(2, TimeUnit.SECONDS);
            peer.send("/GAMEOVER " + id);
        } catch (Exception e) { throw new AssertionError(e); }
    }

    private static void disconnectOnce() throws Exception {
        AtomicInteger count = new AtomicInteger();
        CountDownLatch notice = new CountDownLatch(1);
        try (ServerSocket listener = new ServerSocket(0);
             GameClient client = new GameClient(line -> {}, reason -> {
                 count.incrementAndGet();
                 notice.countDown();
             })) {
            listener.setSoTimeout(3000);
            client.connect("127.0.0.1", listener.getLocalPort());
            try (Socket endpoint = listener.accept()) {
                endpoint.setSoLinger(true, 0);
                for (int i = 0; i < 100; i++) client.send("x".repeat(4096));
            }
            check(notice.await(3, TimeUnit.SECONDS), "disconnect callback timeout");
            client.close();
        }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (Thread.getAllStackTraces().keySet().stream().anyMatch(t -> t.isAlive()
                && t.getName().startsWith("tetris-"))) {
            check(System.nanoTime() < deadline, "client threads leaked");
            Thread.sleep(10);
        }
        check(count.get() == 1, "duplicate disconnect");
        System.out.println("PASS socket reset with queued writes, one disconnect and no leaked threads");
    }
}
