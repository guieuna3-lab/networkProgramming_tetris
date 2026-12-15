package tetris.client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** One reader, ordered asynchronous writes; no socket IO on the Swing EDT. */
public final class GameClient implements AutoCloseable {
    private final Socket socket = new Socket();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "tetris-writer"); t.setDaemon(true); return t;
    });
    private final Consumer<String> onMessage;
    private final Consumer<String> onDisconnect;
    private BufferedWriter out;
    private Thread reader;

    public GameClient(Consumer<String> onMessage, Consumer<String> onDisconnect) {
        this.onMessage = onMessage;
        this.onDisconnect = onDisconnect;
    }

    public void connect(String host, int port) throws IOException {
        socket.connect(new InetSocketAddress(host, port), 5000);
        out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        reader = new Thread(() -> {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) onMessage.accept(line);
                disconnected("서버가 연결을 닫았습니다");
            } catch (IOException e) {
                disconnected("수신 중단: " + e.getMessage());
            }
        }, "tetris-reader");
        reader.setDaemon(true);
        reader.start();
    }

    public void send(String line) {
        if (line == null || line.indexOf('\n') >= 0 || line.indexOf('\r') >= 0)
            throw new IllegalArgumentException("one line required");
        if (closed.get()) return;
        try {
            writer.execute(() -> {
                try {
                    out.write(line); out.newLine(); out.flush();
                } catch (IOException e) { disconnected("송신 실패: " + e.getMessage()); }
            });
        } catch (RejectedExecutionException e) {
            if (!closed.get()) throw e;
        }
    }

    private void disconnected(String reason) {
        if (shutdown()) onDisconnect.accept(reason);
    }

    @Override public void close() { shutdown(); }

    // reader와 writer가 동시에 실패해도 종료 권한을 얻은 스레드만 알린다.
    private boolean shutdown() {
        if (!closed.compareAndSet(false, true)) return false;
        try { socket.close(); } catch (IOException ignored) { }
        writer.shutdownNow();
        return true;
    }
}
