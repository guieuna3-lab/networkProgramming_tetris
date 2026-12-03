
package tetris.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.Random;

import javax.swing.*;

import tetris.game.Board;
import tetris.game.Piece;

public class GameFrame extends JFrame {

    private final Board myBoard = new Board();
    private final Board opponentBoard = new Board();

    private final BoardView myView = new BoardView(myBoard, 24);
    private final BoardView opponentView = new BoardView(opponentBoard, 17);

    private final JLabel statusLabel = new JLabel("상대를 기다리는 중", SwingConstants.CENTER);
    private final JLabel myScoreLabel = new JLabel("점수: 0");
    private final JLabel opponentScoreLabel = new JLabel("점수: 0");
    private final JLabel nextLabel = new JLabel("NEXT: -");

    private final JTextArea chatArea = new JTextArea(4, 30);
    private final JTextField chatInput = new JTextField(20);

    private final Random random = new Random();

    private final Timer timer;

    public GameFrame() {
        setTitle("2인 대전 테트리스");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(10, 10));

        // 상단 상태 표시
        add(statusLabel, BorderLayout.NORTH);

        // 내 게임판
        JPanel myPanel = new JPanel(new BorderLayout());
        myPanel.add(new JLabel("내 게임판", SwingConstants.CENTER), BorderLayout.NORTH);
        myPanel.add(myView, BorderLayout.CENTER);

        JPanel myInfo = new JPanel(new GridLayout(2, 1));
        myInfo.add(nextLabel);
        myInfo.add(myScoreLabel);
        myPanel.add(myInfo, BorderLayout.EAST);

        // 상대 게임판
        JPanel opponentPanel = new JPanel(new BorderLayout());
        opponentPanel.add(new JLabel("상대 게임판", SwingConstants.CENTER), BorderLayout.NORTH);
        opponentPanel.add(opponentView, BorderLayout.CENTER);

        JPanel opponentInfo = new JPanel(new GridLayout(2, 1));
        opponentInfo.add(new JLabel("NEXT: -"));
        opponentInfo.add(opponentScoreLabel);
        opponentPanel.add(opponentInfo, BorderLayout.EAST);

        // 가운데 게임 영역
        JPanel gamePanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 20, 10));
        gamePanel.add(myPanel);
        gamePanel.add(new JLabel("VS"));
        gamePanel.add(opponentPanel);

        add(gamePanel, BorderLayout.CENTER);

        // 하단 채팅 영역
        JPanel chatPanel = new JPanel(new BorderLayout());

        chatArea.setEditable(false);
        chatPanel.add(new JScrollPane(chatArea), BorderLayout.CENTER);

        JPanel inputPanel = new JPanel(new BorderLayout());
        inputPanel.add(chatInput, BorderLayout.CENTER);

        JButton sendButton = new JButton("전송");
        inputPanel.add(sendButton, BorderLayout.EAST);

        chatPanel.add(inputPanel, BorderLayout.SOUTH);
        add(chatPanel, BorderLayout.SOUTH);

        // 블록 낙하 타이머
        timer = new Timer(500, e -> {
            if (!myBoard.move(0, 1)) {
                myBoard.lockPiece();
                spawnNextPiece();
            }
            myView.repaint();
        });

        myView.setFocusable(true);
        bindGameKey(KeyEvent.VK_LEFT, "moveLeft", () -> myBoard.move(-1, 0));
        bindGameKey(KeyEvent.VK_RIGHT, "moveRight", () -> myBoard.move(1, 0));
        bindGameKey(KeyEvent.VK_UP, "rotate", myBoard::rotate);
        bindGameKey(KeyEvent.VK_DOWN, "moveDown", () -> myBoard.move(0, 1));
        bindGameKey(KeyEvent.VK_SPACE, "hardDrop", () -> {
            myBoard.hardDrop();
            spawnNextPiece();
        });

        pack();
        setLocationRelativeTo(null);
    }

    // 네트워크 연결 전, 혼자 화면을 확인하기 위한 실행
    public void startTest() {
        statusLabel.setText("게임 중 (테스트)");
        spawnNextPiece();
        myView.repaint();
        myView.requestFocusInWindow();
        if (myBoard.getCurrentPiece() != null) {
            timer.start();
        }
    }

    private void spawnNextPiece() {
        myScoreLabel.setText("점수: " + myBoard.getScore());

        int type = random.nextInt(7) + 1;
        if (!myBoard.spawn(new Piece(type))) {
            timer.stop();
            statusLabel.setText("게임 종료 (테스트)");
        }
    }

    private void bindGameKey(int keyCode, String name, Runnable action) {
        JRootPane rootPane = getRootPane();
        rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
            .put(KeyStroke.getKeyStroke(keyCode, 0), name);
        rootPane.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (timer.isRunning() && !chatInput.isFocusOwner()) {
                    action.run();
                    myView.repaint();
                }
            }
        });
    }
}
