package tetris.test;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.Arrays;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.Timer;
import tetris.game.*;
import tetris.ui.GameFrame;
import static tetris.test.BoardSyncGuiTest.*;
import static tetris.test.AttackGuiTest.*;

/** 실제 Swing 창과 TCP 소켓을 사용한다. 선택 인자는 실행 증빙을 남길 디렉터리다. */
public class MatchGuiTest {
    private static GameFrame a, b;
    private static Path output;
    private static Path recordingDir;
    private static Timer recording;
    private static int frameNumber;

    static Board mine(GameFrame f) { return board(f, "myBoard"); }
    static Board other(GameFrame f) { return board(f, "opponentBoard"); }
    static JLabel label(GameFrame f, String name) { return (JLabel) field(f, name); }
    static String status(GameFrame f) { return label(f, "statusLabel").getText(); }
    static JTextField input(GameFrame f) { return (JTextField) field(f, "chatInput"); }
    static String chat(GameFrame f) { return ((JTextArea) field(f, "chatArea")).getText(); }
    static JButton rematch(GameFrame f) { return (JButton) field(f, "rematchButton"); }
    static void edt(Runnable action) throws Exception { SwingUtilities.invokeAndWait(action); }

    private static GameFrame open(int port, String name, int side) {
        GameFrame frame = new GameFrame();
        Rectangle bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setLocation(bounds.x + side * Math.max(0, bounds.width - frame.getWidth()), bounds.y);
        frame.setVisible(true);
        frame.connect("127.0.0.1", port, name);
        return frame;
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0) {
            output = Files.createDirectories(Path.of(args[0]));
            recordingDir = Files.createTempDirectory(Path.of("bin"), "recording-");
            System.out.println("Recording directory " + recordingDir);
        }
        try (TestServer server = new TestServer("match-gui")) {
            edt(() -> a = open(server.port, "현빈", 0));
            await(() -> input(a).isEnabled() && !playing(a));
            if (output != null) edt(() -> {
                recording = new Timer(125, e -> capture(recordingDir.resolve(
                        String.format("%05d.png", frameNumber++))));
                recording.start();
            });
            snapshot("01-waiting");
            edt(() -> b = open(server.port, "수민", 1));
            await(() -> playing(a) && playing(b));
            snapshot("02-start");
            edt(() -> {
                action(a, "moveLeft");
                action(a, "hardDrop");
                action(b, "moveRight");
                action(b, "hardDrop");
            });
            await(() -> !mine(a).encode().equals("0".repeat(200))
                    && mine(a).encode().equals(other(b).encode())
                    && !mine(b).encode().equals("0".repeat(200))
                    && mine(b).encode().equals(other(a).encode()));
            snapshot("03-sync");
            edt(() -> {
                prepareDouble(mine(a));
                action(a, "hardDrop");
            });
            await(() -> mine(b).getPendingGarbage() == 1
                    && label(b, "opponentScoreLabel").getText().endsWith("300"));
            edt(() -> {
                check(mine(a).getScore() == 300 && !mine(b).encode().contains("8"), "deferred attack");
                action(b, "hardDrop");
                check(Arrays.stream(mine(b).getCells()[19]).filter(x -> x == 8).count() == 9, "one hole");
                check(mine(b).getPendingGarbage() == 0, "pending reset");
                b.toFront();
                input(b).requestFocusInWindow();
            });
            await(() -> input(b).isFocusOwner() && other(a).encode().equals(mine(b).encode()));
            int[] position = new int[2];
            edt(() -> {
                position[0] = mine(b).getPieceX();
                position[1] = mine(b).getPieceY();
                action(b, "moveLeft");
                check(mine(b).getPieceX() == position[0], "chat consumed game input");
            });
            await(() -> mine(b).getPieceY() > position[1]);
            String message = "한 판 더!  a|b / c ^^";
            edt(() -> {
                input(b).setText(message);
                input(b).postActionEvent();
            });
            await(() -> chat(a).equals("수민: " + message + "\n") && chat(b).equals("나: " + message + "\n")
                    && ((Component) field(b, "myView")).isFocusOwner());
            edt(() -> {
                action(b, "moveLeft");
                check(mine(b).getPieceX() == position[0] - 1, "input not restored");
            });
            System.out.println("PASS fixture: 300 points, 1 pending row, 9 grey cells on lock, board sync");
            System.out.println("PASS chat exactly once, focus blocks only keys, gravity continues, move after Enter");
            snapshot("04-attack-chat");
            // 생성 지점을 막을 때까지 실제 고정 액션을 반복한다.
            for (int n = 0; n < 25; n++) {
                boolean[] active = new boolean[1];
                edt(() -> {
                    active[0] = playing(b);
                    if (active[0]) action(b, "hardDrop");
                });
                if (!active[0]) break;
                if (output != null) Thread.sleep(180);
            }
            await(() -> rematch(a).isEnabled() && rematch(b).isEnabled());
            edt(() -> {
                check(status(a).contains("승리") && status(b).contains("패배"), "first result");
                check(!timer(a).isRunning() && !timer(b).isRunning(), "timers after result");
                check(mine(b).getCurrentPiece() == null, "spawn failure");
                input(a).setText("GG");
                input(a).postActionEvent();
            });
            await(() -> chat(b).endsWith("현빈: GG\n"));
            snapshot("05-result");
            voteAndRestart(1, 0);
            snapshot("07-rematch");
            edt(() -> {
                mine(a).getCells()[0][0] = 3;
                mine(a).receiveAttack(1);
                action(a, "hardDrop");
                check(mine(a).isToppedOut(), "fixture top out");
            });
            await(() -> rematch(a).isEnabled() && rematch(b).isEnabled());
            edt(() -> check(status(b).contains("승리") && status(a).contains("패배"), "second result"));
            snapshot("08-second-result");
            voteAndRestart(1, 1);
            edt(() -> {
                for (GameFrame frame : new GameFrame[]{a, b}) {
                    mine(frame).getCells()[0][0] = 1;
                    mine(frame).receiveAttack(1);
                    action(frame, "hardDrop");
                }
            });
            await(() -> rematch(a).isEnabled() && rematch(b).isEnabled());
            edt(() -> {
                check(status(a).contains("승리") != status(b).contains("승리"), "third winner");
                check((int) field(a, "wins") + (int) field(b, "wins") == 3, "three wins");
                check((int) field(a, "losses") + (int) field(b, "losses") == 3, "three losses");
                // 같은 판의 RESULT를 한 번 더 전달해도 전적이 변하지 않아야 한다.
                try {
                    var receive = GameFrame.class.getDeclaredMethod("receive", String.class);
                    receive.setAccessible(true);
                    String before = label(a, "recordLabel").getText();
                    receive.invoke(a, "/RESULT 1");
                    check(before.equals(label(a, "recordLabel").getText()), "duplicate result");
                } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            });
            snapshot("09-third-result");
            System.out.println("PASS 3 rounds: spawn failure, garbage top out, simultaneous loss, duplicate RESULT");
            edt(() -> {
                if (recording != null) recording.stop();
                rematch(a).doClick(0);
                rematch(b).doClick(0);
            });
            await(() -> playing(a) && playing(b));
            edt(() -> {
                mine(a).receiveAttack(2);
                b.dispose();
            });
            await(() -> status(a).contains("나갔습니다"));
            edt(() -> {
                check(!timer(a).isRunning() && !rematch(a).isEnabled(), "departure");
                String board = mine(a).encode();
                action(a, "hardDrop");
                check(board.equals(mine(a).encode()), "action after departure");
                b = open(server.port, "수민", 1);
            });
            await(() -> playing(a) && playing(b));
            edt(() -> check(mine(a).getPendingGarbage() == 0 && mine(a).getScore() == 0, "room reuse"));
            server.close();
            await(() -> status(a).contains("서버 연결 종료") && status(b).contains("서버 연결 종료"));
            edt(() -> {
                for (GameFrame frame : new GameFrame[]{a, b}) {
                    check(!timer(frame).isRunning() && !rematch(frame).isEnabled()
                            && !input(frame).isEnabled(), "disconnected controls");
                }
            });
            snapshot("10-disconnected");
            System.out.println("PASS close during play, replacement, server stops first, both windows stopped");
        } finally {
            edt(() -> {
                if (recording != null) recording.stop();
                if (a != null) a.dispose();
                if (b != null) b.dispose();
            });
        }
        await(() -> Thread.getAllStackTraces().keySet().stream()
                .noneMatch(t -> t.isAlive() && t.getName().startsWith("tetris-")));
        System.out.println("PASS no client threads left");
    }

    private static void voteAndRestart(int wins, int losses) throws Exception {
        edt(() -> rematch(a).doClick(0));
        await(() -> status(b).contains("재대결을 원합니다"));
        edt(() -> check(!rematch(a).isEnabled() && !playing(a) && !playing(b), "one vote"));
        if (losses == 0) snapshot("06-vote");
        edt(() -> rematch(b).doClick(0));
        await(() -> playing(a) && playing(b));
        edt(() -> {
            for (GameFrame frame : new GameFrame[]{a, b}) {
                check(mine(frame).getScore() == 0 && mine(frame).getPendingGarbage() == 0
                        && !mine(frame).isToppedOut() && mine(frame).encode().equals("0".repeat(200))
                        && other(frame).encode().equals("0".repeat(200))
                        && label(frame, "opponentScoreLabel").getText().endsWith(" 0")
                        && mine(frame).getCurrentPiece() != null && field(frame, "nextPiece") != null
                        && !rematch(frame).isEnabled(), "round reset");
            }
            check(label(a, "recordLabel").getText().equals(wins + "승 " + losses + "패")
                    && label(b, "recordLabel").getText().equals(losses + "승 " + wins + "패"), "session record");
        });
        System.out.println("PASS rematch reset, retained record: " + wins + "W " + losses + "L");
    }

    // 선택적으로 두 창의 실제 콘텐츠만 나란히 렌더링한다. 대기 시간은 시연 속도에만 사용한다.
    private static void snapshot(String name) throws Exception {
        if (output == null) return;
        edt(() -> capture(output.resolve(name + ".png")));
        Thread.sleep(1200);
    }

    private static void capture(Path file) {
        Container content = a.getContentPane();
        int w = content.getWidth(), h = content.getHeight();
        BufferedImage image = new BufferedImage(2 * w + 8, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(new Color(40, 49, 61));
            g.fillRect(0, 0, image.getWidth(), h);
            if (b == null) g.translate(w / 2, 0);
            content.printAll(g);
            if (b != null) {
                g.translate(w + 8, 0);
                b.getContentPane().printAll(g);
            }
            ImageIO.write(image, "png", file.toFile());
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        finally { g.dispose(); }
    }
}
