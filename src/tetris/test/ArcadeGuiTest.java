package tetris.test;

import java.awt.image.BufferedImage;
import java.net.ServerSocket;
import java.nio.file.*;
import javax.imageio.ImageIO;
import javax.swing.*;
import tetris.game.*;
import tetris.ui.*;
import static tetris.test.BoardSyncGuiTest.*;
import static tetris.test.MatchGuiTest.*;
import static tetris.test.AttackGuiTest.action;

/** 메뉴부터 시작하여 CPU와의 한 판, 재대결, 직접 방 만들기와 접속을 검사한다. */
public final class ArcadeGuiTest {
    private static ArcadeMain menu, guest;
    static GameFrame game(ArcadeMain m) { return (GameFrame) field(m,"game"); }
    static void click(ArcadeMain m,String name) { ((JButton) field(m,name)).doClick(0); }
    static void set(ArcadeMain m,String name,String value) { ((JTextField) field(m,name)).setText(value); }

    static void close(ArcadeMain m) {
        if (m == null) return;
        if (game(m) != null) game(m).dispose();
        m.dispose();
    }

    private static void save(JFrame frame,Path file) {
        var pane = frame.getContentPane();
        BufferedImage shot = new BufferedImage(pane.getWidth(),pane.getHeight(),BufferedImage.TYPE_INT_RGB);
        var g = shot.createGraphics();
        try {
            pane.printAll(g);
            ImageIO.write(shot,"png",file.toFile());
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        finally { g.dispose(); }
    }

    public static void main(String[] args) throws Exception {
        Path dir = args.length == 0 ? null : Files.createDirectories(Path.of(args[0]));
        try {
            edt(() -> {
                menu = new ArcadeMain();
                menu.setVisible(true);
                set(menu,"player","ORION");
                if (dir != null) save(menu,dir.resolve("launcher.png"));
                set(menu,"player","bad name");
                click(menu,"normal");
                check(!((JLabel)field(menu,"message")).getText().isEmpty(), "invalid name");
                set(menu,"player","NOVA");
                click(menu,"normal");
            });
            await(() -> game(menu) != null && field(game(menu),"phase").toString().equals("COUNTDOWN"));
            edt(() -> {
                GameFrame f = game(menu);
                check(status(f).contains("NOVA-CPU"),"avoid name collision");
                action(f,"hardDrop");
                check(mine(f).encode().equals("0".repeat(200)), "countdown");
            });
            await(() -> playing(game(menu)));
            edt(() -> {
                GameFrame f = game(menu);
                PieceQueue q = (PieceQueue) field(f,"pieces");
                Piece before = q.peek();
                action(f,"hold");
                action(f,"hold");
                check(mine(f).getCurrentPiece() == before && !q.available(), "hold once");
                action(f,"ghost");
                check(!(boolean) field(field(f,"myView"),"ghost"), "toggle ghost");
                action(f,"ghost");
                action(f,"hardDrop");
                check(q.available(), "hold after lock");
            });
            await(() -> other(game(menu)).encode().chars().filter(c -> c != '0').count() == 4);
            edt(() -> {
                GameFrame f = game(menu);
                if (dir != null) save(f,dir.resolve("cpu.png"));
                mine(f).receiveAttack(21);
                action(f,"hardDrop");
            });
            await(() -> rematch(game(menu)).isEnabled() && chat(game(menu)).contains("GG!"));
            edt(() -> rematch(game(menu)).doClick(0));
            await(() -> playing(game(menu)));
            edt(() -> {
                check((int) field(game(menu),"losses") == 1,"record");
                check(((PieceQueue)field(game(menu),"pieces")).held() == null,"clear hold");
                game(menu).dispose();
            });
            await(() -> menu.isShowing() && game(menu) == null);
            System.out.println("PASS launcher, countdown, hold, ghost, CPU over TCP, result, rematch, return to menu");

            int port;
            try (ServerSocket socket = new ServerSocket(0)) { port = socket.getLocalPort(); }
            edt(() -> {
                set(menu,"port",Integer.toString(port));
                click(menu,"host");
            });
            await(() -> game(menu) != null && input(game(menu)).isEnabled());
            edt(() -> {
                GameFrame host = game(menu);
                input(host).setText("아직 대기 중");
                input(host).postActionEvent();
                check(chat(host).isEmpty() && input(host).getText().equals("아직 대기 중"),
                        "waiting chat should not appear sent");
                input(host).setText("");
                guest = new ArcadeMain();
                guest.setVisible(true);
                set(guest,"player","LUNA");
                set(guest,"port",Integer.toString(port));
                click(guest,"join");
            });
            await(() -> game(guest) != null && playing(game(guest)) && playing(game(menu)));
            edt(() -> action(game(guest),"hardDrop"));
            await(() -> !other(game(menu)).encode().equals("0".repeat(200)));
            edt(() -> game(menu).dispose());
            await(() -> field(game(guest),"phase").toString().equals("DISCONNECTED"));
            System.out.println("PASS two launchers, host, loopback join, drop and host shutdown");
        } finally {
            edt(() -> { close(guest); close(menu); });
        }
        await(() -> Thread.getAllStackTraces().keySet().stream().noneMatch(
                t -> t.isAlive() && (t.getName().startsWith("tetris-") || t.getName().startsWith("room-writer-"))));
        System.out.println("PASS client, audio, host and CPU threads stopped");
    }
}
