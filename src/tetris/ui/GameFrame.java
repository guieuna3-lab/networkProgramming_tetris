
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
    private tetris.client.GameClient client;
    private int playerId;
    private boolean started;
    private boolean disposed;

    public void connect(String host, int port, String name) {
        client = new tetris.client.GameClient(
            line -> SwingUtilities.invokeLater(() -> receive(line)),
            reason -> SwingUtilities.invokeLater(() -> {
                if (disposed) return;
                started = false;
                timer.stop();
                statusLabel.setText(reason);
            }));
        Thread connector = new Thread(() -> {
            try {
                client.connect(host, port);
                client.send("/JOIN " + name);
            } catch (java.io.IOException | IllegalArgumentException e) {
                client.close();
                SwingUtilities.invokeLater(() -> {
                    if (!disposed) statusLabel.setText("연결 실패: " + e.getMessage());
                });
            }
        }, "tetris-connect");
        connector.setDaemon(true);
        connector.start();
    }

    private void receive(String line) {
        if (disposed) return;
        String[] parts = line.split(" ", 2);
        String body = parts.length == 2 ? parts[1] : "";
        try {
            switch (parts[0]) {
                case "/JOIN_OK" -> {
                    playerId = tetris.common.BoardCodec.number(body);
                    statusLabel.setText("상대를 기다리는 중 (ID " + playerId + ")");
                }
                case "/START" -> {
                    if (playerId == 0) return;
                    timer.stop();
                    myBoard.reset();
                    opponentBoard.reset();
                    opponentScoreLabel.setText("점수: 0");
                    started = true;
                    statusLabel.setText("게임 중 - 상대: " + body);
                    spawnNextPiece();
                    if (myBoard.getCurrentPiece() != null) timer.start();
                    myView.repaint();
                    opponentView.repaint();
                    myView.requestFocusInWindow();
                }
                case "/BOARD" -> {
                    if (!started) return;
                    var message = tetris.common.BoardCodec.parse(body);
                    if (message.playerId() == playerId) return;
                    int[][] cells = Board.decode(message.cells());
                    for (int r = 0; r < 20; r++)
                        System.arraycopy(cells[r], 0, opponentBoard.getCells()[r], 0, 10);
                    opponentScoreLabel.setText("점수: " + message.score());
                    opponentView.repaint();
                }
                case "/JOIN_FAIL" -> {
                    statusLabel.setText("입장 실패: " + body);
                    JOptionPane.showMessageDialog(this, "입장 실패: " + body);
                    dispose();
                }
                case "/ERROR" -> statusLabel.setText(body);
                default -> { }
            }
        } catch (IllegalArgumentException e) {
            statusLabel.setText("잘못된 서버 메시지: " + e.getMessage());
        }
    }

    @Override public void dispose() {
        disposed = true;
        timer.stop();
        if (client != null) client.close();
        super.dispose();
    }

    // lockPiece/hardDrop already clear lines and update the score.
    private void afterLock() {
        if (client != null && started && playerId > 0)
            client.send("/BOARD " + playerId + " " + myBoard.getScore() + " " + myBoard.encode());
        spawnNextPiece();
        myView.repaint();
    }

    public GameFrame() {
        setTitle("2인 대전 테트리스");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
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
        JPanel chatButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        chatButtons.add(sendButton);
        for (String emoticon : new String[] {"^^", "ㅠㅠ", "GG"}) {
            JButton button = new JButton(emoticon);
            button.setFocusable(false);
            button.addActionListener(e -> chatInput.replaceSelection(emoticon));
            chatButtons.add(button);
        }
        inputPanel.add(chatButtons, BorderLayout.EAST);
        chatInput.addActionListener(e -> sendChat());
        sendButton.addActionListener(e -> sendChat());

        chatPanel.add(inputPanel, BorderLayout.SOUTH);
        add(chatPanel, BorderLayout.SOUTH);

        // 블록 낙하 타이머
        timer = new Timer(500, e -> {
            if (!myBoard.move(0, 1)) {
                myBoard.lockPiece();
                afterLock();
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
            afterLock();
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
            statusLabel.setText("블록 생성 불가 - 로컬 진행 종료");
        }
    }

    private void sendChat() {
        String message = chatInput.getText().strip();
        if (message.isEmpty()) {
            return;
        }

        chatArea.append("나: " + message + "\n");
        chatArea.setCaretPosition(chatArea.getDocument().getLength());
        chatInput.setText("");
        myView.requestFocusInWindow();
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
