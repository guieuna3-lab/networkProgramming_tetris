package tetris.test;

import java.net.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;

// 테스트별 임시 포트에서 서버를 시작하고 실패 시에도 종료한다.
final class TestServer implements AutoCloseable {
    final int port;
    private final Process process;

    TestServer(String name) throws Exception {
        try (ServerSocket reservation = new ServerSocket(0)) { port = reservation.getLocalPort(); }
        Files.createDirectories(Path.of("logs"));
        process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
            "-cp", System.getProperty("java.class.path"), "tetris.server.ServerMain", "" + port)
            .redirectErrorStream(true).redirectOutput(Path.of("logs/" + name + "-server.log").toFile()).start();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (process.isAlive()) {
                try (Socket probe = new Socket("127.0.0.1", port)) { return; }
                catch (java.io.IOException e) {
                    if (System.nanoTime() > deadline) throw e;
                    Thread.sleep(30);
                }
            }
            throw new java.io.IOException("서버 시작 실패");
        } catch (Exception e) {
            close();
            throw e;
        }
    }

    @Override public void close() throws InterruptedException {
        process.destroy();
        if (!process.waitFor(3, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            if (!process.waitFor(3, TimeUnit.SECONDS)) throw new AssertionError("서버 종료 실패");
        }
    }
}
