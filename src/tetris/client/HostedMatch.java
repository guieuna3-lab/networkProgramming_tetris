package tetris.client;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import tetris.server.GameServer;

/** 런처에서 연 경기의 리스너와 선택적인 CPU를 함께 정리한다. */
public final class HostedMatch implements AutoCloseable {
    private final ServerSocket listener;
    private CpuPlayer cpu;

    public HostedMatch(int port, boolean practice, boolean fast, String player) throws IOException {
        listener = practice ? new ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"))
                : new ServerSocket(port);
        Thread accept = new Thread(() -> {
            try { new GameServer().serve(listener); }
            catch (IOException e) { System.err.println(e.getMessage()); }
        }, "tetris-host");
        accept.setDaemon(true);
        accept.start();
        if (practice) {
            try {
                cpu = new CpuPlayer(fast);
                cpu.connect(port(), player.equals("NOVA") ? "NOVA-CPU" : "NOVA");
            } catch (IOException e) {
                close();
                throw e;
            }
        }
    }

    public int port() { return listener.getLocalPort(); }

    @Override public void close() {
        try { listener.close(); } catch (IOException ignored) { }
        if (cpu != null) cpu.close();
    }
}
