
package tetris.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.Random;

import javax.swing.*;

import tetris.client.GameClient;
import tetris.common.BoardCodec;
import tetris.common.Protocol;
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
    private GameClient client;
    private final JButton sendButton = new JButton("전송");
    private final JPanel chatButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
    private String nickname;
    private Piece nextPiece;
    private boolean local;
    private int playerId;
    private enum Phase { WAITING, PLAYING, AWAITING_RESULT, FINISHED, DISCONNECTED }
    private Phase phase = Phase.WAITING;
    private final JLabel recordLabel = new JLabel("0승 0패");
    private final JButton rematchButton = new JButton("재대결");
    private int wins;
    private int losses;
    private String opponent;
    private String resultText;
    private boolean disposed;

    public void connect(String host, int port, String name) {
        if (client != null || local || disposed) return;
        nickname = name;
        setTitle("2인 대전 테트리스 · " + name);
        statusLabel.setText("서버에 연결 중");
        client = new GameClient(
            line -> SwingUtilities.invokeLater(() -> receive(line)),
            reason -> SwingUtilities.invokeLater(() -> {
                if (disposed) return;
                playerId = 0;
                setChatEnabled(false);
                stop(Phase.DISCONNECTED, "서버 연결 종료 · " + reason);
            }));
        Thread connector = new Thread(() -> {
            try {
                client.connect(host, port);
                client.send("/JOIN " + name);
            } catch (java.io.IOException | IllegalArgumentException e) {
                client.close();
                SwingUtilities.invokeLater(() -> {
                    if (!disposed) stop(Phase.DISCONNECTED, "연결 실패: " + e.getMessage());
                });
            }
        }, "tetris-connect");
        connector.setDaemon(true);
        connector.start();
    }

    private void receive(String line) {
        if (disposed || phase == Phase.DISCONNECTED) return;
        String[] parts = line.split(" ", 2);
        String body = parts.length == 2 ? parts[1] : "";
        try {
            switch (parts[0]) {
                case "/JOIN_OK" -> {
                    playerId = BoardCodec.number(body);
                    setChatEnabled(playerId > 0);
                    statusLabel.setText("상대를 기다리는 중 (ID " + playerId + ")");
                }
                case "/START" -> {
                    if (playerId == 0 || body.isBlank()
                            || (phase != Phase.WAITING && phase != Phase.FINISHED)) return;
                    opponent = body;
                    startRound("게임 중 · " + nickname + " vs " + opponent);
                }
                case "/ATTACK" -> {
                    if (phase != Phase.PLAYING) return;
                    var attack = Protocol.parseAttack(body);
                    if (attack.playerId() != playerId) myBoard.receiveAttack(attack.lines());
                }
                case "/CHAT" -> {
                    String[] fields = body.split(" ", 2);
                    if (playerId > 0 && fields.length == 2 && !fields[1].isBlank())
                        appendChat(fields[0], fields[1]);
                }
                case "/BOARD" -> {
                    if (phase != Phase.PLAYING) return;
                    var message = BoardCodec.parse(body);
                    if (message.playerId() == playerId) return;
                    int[][] cells = Board.decode(message.cells());
                    for (int r = 0; r < 20; r++)
                        System.arraycopy(cells[r], 0, opponentBoard.getCells()[r], 0, 10);
                    opponentScoreLabel.setText("점수: " + message.score());
                    opponentView.repaint();
                }
                case "/RESULT" -> {
                    if (phase != Phase.PLAYING && phase != Phase.AWAITING_RESULT) return;
                    int winner = BoardCodec.number(body);
                    if (winner < 1) return;
                    if (winner == playerId) wins++;
                    else losses++;
                    resultText = (winner == playerId ? "승리!" : "패배") + " · " + nickname + " vs " + opponent;
                    recordLabel.setText(wins + "승 " + losses + "패");
                    stop(Phase.FINISHED, resultText);
                    rematchButton.setEnabled(true);
                }
                case "/REMATCH" -> {
                    if (phase == Phase.FINISHED && rematchButton.isEnabled() && body.equals(opponent))
                        statusLabel.setText(resultText + " · " + body + "님이 재대결을 원합니다");
                }
                case "/OPP_LEFT" -> {
                    if (!body.equals(opponent)) return;
                    stop(Phase.WAITING, body + "님이 나갔습니다 · 새 상대 대기 중");
                    opponent = null;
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
        stop(Phase.DISCONNECTED, "창 닫기");
        if (client != null) client.close();
        super.dispose();
    }

    // 두 고정 경로 모두 이미 줄과 점수를 계산했다. 같은 큐에 공격부터 넣는다.
    private void afterLock(int clearedLines) {
        if (phase != Phase.PLAYING) return;
        if (!local) {
            int attack = Board.attackFor(clearedLines);
            if (attack > 0) client.send("/ATTACK " + playerId + " " + attack);
            client.send("/BOARD " + playerId + " " + myBoard.getScore() + " " + myBoard.encode());
        }
        spawnNextPiece();
        myView.repaint();
    }

    public GameFrame() {
        setTitle("2인 대전 테트리스");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout(10, 10));

        // 상단 상태 표시
        ((JPanel) getContentPane()).setBorder(BorderFactory.createEmptyBorder(8, 10, 10, 10));
        statusLabel.setFont(statusLabel.getFont().deriveFont(15f));
        JPanel header = new JPanel(new BorderLayout(10, 0));
        header.add(recordLabel, BorderLayout.WEST);
        header.add(statusLabel, BorderLayout.CENTER);
        header.add(rematchButton, BorderLayout.EAST);
        rematchButton.setEnabled(false);
        rematchButton.setFocusable(false);
        rematchButton.addActionListener(e -> {
            if (phase != Phase.FINISHED || !rematchButton.isEnabled()) return;
            rematchButton.setEnabled(false);
            client.send("/REMATCH");
            statusLabel.setText(resultText + " · 상대 동의 대기 중");
        });
        add(header, BorderLayout.NORTH);

        // 내 게임판
        JPanel myPanel = new JPanel(new BorderLayout());
        myPanel.add(new JLabel("내 게임판", SwingConstants.CENTER), BorderLayout.NORTH);
        myPanel.add(myView, BorderLayout.CENTER);

        JPanel myInfo = new JPanel(new GridLayout(2, 1));
        myInfo.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));
        myInfo.setPreferredSize(new java.awt.Dimension(98, 140));
        nextLabel.setHorizontalTextPosition(SwingConstants.CENTER);
        nextLabel.setVerticalTextPosition(SwingConstants.TOP);
        nextLabel.setIconTextGap(8);
        myInfo.add(nextLabel);
        myInfo.add(myScoreLabel);
        myPanel.add(myInfo, BorderLayout.EAST);

        // 상대 게임판
        JPanel opponentPanel = new JPanel(new BorderLayout());
        opponentPanel.add(new JLabel("상대 게임판", SwingConstants.CENTER), BorderLayout.NORTH);
        opponentPanel.add(opponentView, BorderLayout.CENTER);

        JPanel opponentInfo = new JPanel(new GridLayout(1, 1));
        opponentInfo.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));
        opponentInfo.setPreferredSize(new java.awt.Dimension(98, 140));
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
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatPanel.add(new JScrollPane(chatArea), BorderLayout.CENTER);

        JPanel inputPanel = new JPanel(new BorderLayout());
        inputPanel.add(chatInput, BorderLayout.CENTER);

        sendButton.setFocusable(false);
        chatButtons.add(sendButton);
        for (String emoticon : new String[] {"^^", "ㅠㅠ", "GG"}) {
            JButton button = new JButton(emoticon);
            button.setFocusable(false);
            button.addActionListener(e -> {
                chatInput.replaceSelection(emoticon);
                chatInput.requestFocusInWindow();
            });
            chatButtons.add(button);
        }
        inputPanel.add(chatButtons, BorderLayout.EAST);
        chatInput.addActionListener(e -> sendChat());
        sendButton.addActionListener(e -> sendChat());

        setChatEnabled(false);
        chatPanel.add(inputPanel, BorderLayout.SOUTH);
        add(chatPanel, BorderLayout.SOUTH);

        // 블록 낙하 타이머
        timer = new Timer(500, e -> {
            if (phase != Phase.PLAYING) return;
            if (!myBoard.move(0, 1)) {
                afterLock(myBoard.lockPiece());
            }
            myView.repaint();
        });

        myView.setFocusable(true);
        bindGameKey(KeyEvent.VK_LEFT, "moveLeft", () -> myBoard.move(-1, 0));
        bindGameKey(KeyEvent.VK_RIGHT, "moveRight", () -> myBoard.move(1, 0));
        bindGameKey(KeyEvent.VK_UP, "rotate", myBoard::rotate);
        bindGameKey(KeyEvent.VK_DOWN, "moveDown", () -> myBoard.move(0, 1));
        bindGameKey(KeyEvent.VK_SPACE, "hardDrop", () -> afterLock(myBoard.hardDrop()));

        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(null);
    }

    // 네트워크 연결 전, 혼자 화면을 확인하기 위한 실행
    public void startTest() {
        if (client != null || disposed) return;
        local = true;
        setChatEnabled(true);
        startRound("게임 중 (로컬 테스트)");
    }

    private void stop(Phase next, String status) {
        phase = next;
        timer.stop();
        rematchButton.setEnabled(false);
        statusLabel.setText(status);
    }

    private void startRound(String status) {
        timer.stop();
        myBoard.reset();
        opponentBoard.reset();
        opponentScoreLabel.setText("점수: 0");
        phase = Phase.PLAYING;
        rematchButton.setEnabled(false);
        resultText = null;
        statusLabel.setText(status);
        nextPiece = new Piece(random.nextInt(7) + 1);
        spawnNextPiece();
        if (phase == Phase.PLAYING) timer.start();
        myView.repaint();
        opponentView.repaint();
        myView.requestFocusInWindow();
    }

    private void spawnNextPiece() {
        myScoreLabel.setText("점수: " + myBoard.getScore());
        if (myBoard.isToppedOut() || !myBoard.spawn(nextPiece)) {
            nextLabel.setText("NEXT: -");
            nextLabel.setIcon(null);
            if (local) stop(Phase.WAITING, "로컬 테스트 종료");
            else {
                stop(Phase.AWAITING_RESULT, "결과를 기다리는 중");
                client.send("/GAMEOVER " + playerId);
            }
            return;
        }
        nextPiece = new Piece(random.nextInt(7) + 1);
        nextLabel.setIcon(BoardView.preview(nextPiece));
        nextLabel.setText("NEXT: " + "IOTSZJL".charAt(nextPiece.getType() - 1));
    }

    private void setChatEnabled(boolean enabled) {
        chatInput.setEnabled(enabled);
        for (var button : chatButtons.getComponents()) button.setEnabled(enabled);
    }

    private void sendChat() {
        String message = chatInput.getText().replace('\r', ' ').replace('\n', ' ');
        if (!chatInput.isEnabled() || message.isBlank()) return;
        if (!local) client.send(Protocol.chatLine(nickname, message));
        appendChat("나", message);
        chatInput.setText("");
        myView.requestFocusInWindow();
    }

    private void appendChat(String from, String message) {
        chatArea.append(from + ": " + message + "\n");
        chatArea.setCaretPosition(chatArea.getDocument().getLength());
    }

    private void bindGameKey(int keyCode, String name, Runnable action) {
        JRootPane rootPane = getRootPane();
        rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
            .put(KeyStroke.getKeyStroke(keyCode, 0), name);
        rootPane.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (phase == Phase.PLAYING && timer.isRunning() && !chatInput.isFocusOwner()) {
                    action.run();
                    myView.repaint();
                }
            }
        });
    }
}
