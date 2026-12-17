package tetris.test;

import java.awt.event.ActionEvent;
import java.util.Arrays;
import javax.swing.*;
import tetris.game.*;
import tetris.ui.GameFrame;
import tetris.test.BoardSyncTest.Peer;
import static tetris.test.BoardSyncGuiTest.*;

// 실제 서버의 다른 쪽 소켓에서 프레임이 보낸 줄의 순서와 개수를 확인한다.
public class AttackGuiTest {
    static void prepareDouble(Board board) {
        board.reset();
        for (int r = 18; r <= 19; r++) {
            Arrays.fill(board.getCells()[r], 7);
            board.getCells()[r][4] = board.getCells()[r][5] = 0;
        }
        board.getCells()[17][1] = 3;
        check(board.spawn(new Piece(2)), "O 블록 생성");
    }

    static void action(GameFrame frame, String action) {
        frame.getRootPane().getActionMap().get(action).actionPerformed(new ActionEvent(frame, 0, action));
    }

    public static void main(String[] args) throws Exception {
        GameFrame[] frames = new GameFrame[1];
        try (TestServer server = new TestServer("attack-gui"); Peer peer = new Peer(server.port)) {
            peer.join("수민");
            SwingUtilities.invokeAndWait(() -> {
                frames[0] = new GameFrame();
                frames[0].setVisible(true);
                check(!((JTextField) field(frames[0], "chatInput")).isEnabled(), "입장 전 채팅");
                frames[0].connect("127.0.0.1", server.port, "현빈");
            });
            GameFrame frame = frames[0];
            peer.expect("/START 현빈");
            await(() -> timer(frame).isRunning());
            for (boolean natural : new boolean[]{false, true}) {
                SwingUtilities.invokeAndWait(() -> {
                    Board board = board(frame, "myBoard");
                    prepareDouble(board);
                    if (natural) {
                        while (board.move(0, 1)) { }
                    } else {
                        Piece preview = (Piece) field(frame, "nextPiece");
                        check(((JLabel) field(frame, "nextLabel")).getText().endsWith(
                                "" + "IOTSZJL".charAt(preview.getType() - 1)), "NEXT 표시");
                        action(frame, "hardDrop");
                        check(board.getCurrentPiece() == preview, "NEXT 불일치");
                    }
                });
                peer.expect("/ATTACK 2 1");
                peer.expect("/BOARD 2 300 " + "0".repeat(191) + "3" + "0".repeat(8));
                peer.quiet();
                System.out.println("PASS " + (natural ? "Timer" : "Space + NEXT") + " ATTACK 2 1 -> BOARD 2 300 once");
            }
            SwingUtilities.invokeAndWait(() -> {
                JTextField input = (JTextField) field(frame, "chatInput");
                input.setText("   ");
                input.postActionEvent();
                input.setText("");
                JPanel buttons = (JPanel) field(frame, "chatButtons");
                for (int i = 1; i < 4; i++) ((JButton) buttons.getComponent(i)).doClick(0);
                ((JButton) field(frame, "sendButton")).doClick(0);
            });
            peer.expect("/CHAT 현빈 ^^ㅠㅠGG");
            peer.quiet();
            System.out.println("PASS emoticons, send button, no empty chat");
            SwingUtilities.invokeAndWait(() -> {
                JTextField input = (JTextField) field(frame, "chatInput");
                input.setText("작성 중");
                JPanel buttons = (JPanel) field(frame, "chatButtons");
                ((JButton) buttons.getComponent(5)).doClick(0);
                check(input.getText().equals("작성 중"), "quick message lost draft");
            });
            peer.expect("/CHAT 현빈 한 판 더!");
            peer.quiet();
            System.out.println("PASS quick chat once, draft preserved");
        } finally {
            SwingUtilities.invokeAndWait(() -> { if (frames[0] != null) frames[0].dispose(); });
        }
    }
}
