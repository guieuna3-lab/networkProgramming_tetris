package tetris.ui;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import static tetris.ui.Art.*;
import static tetris.ui.SoundDeck.Cue.*;
import tetris.game.PieceQueue;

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
    private final BoardView opponentView = new BoardView(opponentBoard, 24, PINK);

    private final JLabel statusLabel = new JLabel("상대를 기다리는 중", SwingConstants.CENTER);
    private final JLabel myScoreLabel = new JLabel("점수: 0");
    private final JLabel opponentScoreLabel = new JLabel("점수: 0");
    private final JLabel nextLabel = new JLabel("NEXT: -");

    private final JTextArea chatArea = new JTextArea(4, 30);
    private final JTextField chatInput = new JTextField(20);

    private final PieceQueue pieces = new PieceQueue();
    private final Arena arena = new Arena(myView, opponentView, myBoard, pieces,
            myScoreLabel, opponentScoreLabel, nextLabel);
    private final SoundDeck audio = new SoundDeck();
    private final Timer animation;
    private long countdownStart;
    private int countdown;
    private int chain;
    private final java.util.List<Timer> impacts = new java.util.ArrayList<>();

    private final Timer timer;
    private GameClient client;
    private final JButton sendButton = new JButton("전송");
    private final JPanel chatButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
    private String nickname;
    private Piece nextPiece;
    private boolean local;
    private int playerId;
    private enum Phase { WAITING, COUNTDOWN, PLAYING, AWAITING_RESULT, FINISHED, DISCONNECTED }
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
        setTitle("ORBIT DROP  ·  " + name);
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
                    arena.waiting(nickname);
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
                    if (!inRound()) return;
                    var attack = Protocol.parseAttack(body);
                    if (attack.playerId() != playerId) {
                        myBoard.receiveAttack(attack.lines());
                        launch(true, attack.lines());
                    }
                }
                case "/CHAT" -> {
                    String[] fields = body.split(" ", 2);
                    if (playerId > 0 && fields.length == 2 && !fields[1].isBlank())
                        appendChat(fields[0], fields[1]);
                }
                case "/BOARD" -> {
                    if (!inRound()) return;
                    var message = BoardCodec.parse(body);
                    if (message.playerId() == playerId) return;
                    int[][] cells = Board.decode(message.cells());
                    for (int r = 0; r < 20; r++)
                        System.arraycopy(cells[r], 0, opponentBoard.getCells()[r], 0, 10);
                    opponentScoreLabel.setText("점수: " + message.score());
                    opponentView.repaint();
                }
                case "/RESULT" -> {
                    if (!inRound() && phase != Phase.AWAITING_RESULT) return;
                    int winner = BoardCodec.number(body);
                    if (winner < 1) return;
                    if (winner == playerId) wins++;
                    else losses++;
                    resultText = (winner == playerId ? "승리!" : "패배") + " · " + nickname + " vs " + opponent;
                    recordLabel.setText(wins + "승 " + losses + "패");
                    stop(Phase.FINISHED, resultText);
                    boolean won = winner == playerId;
                    arena.banner(won ? "WIN" : "LOSE", won ? GOLD : PINK);
                    audio.play(won ? WIN : LOSE);
                    rematchButton.setEnabled(true);
                }
                case "/REMATCH" -> {
                    if (phase == Phase.FINISHED && rematchButton.isEnabled() && body.equals(opponent))
                        statusLabel.setText(body + "님이 재대결을 원합니다");
                }
                case "/OPP_LEFT" -> {
                    if (!body.equals(opponent)) return;
                    stop(Phase.WAITING, body + "님이 나갔습니다 · 새 상대 대기 중");
                    opponentBoard.reset();
                    opponentScoreLabel.setText("점수: 0");
                    arena.waiting(nickname);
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
        animation.stop();
        audio.close();
        if (client != null) client.close();
        super.dispose();
    }

    private boolean inRound() {
        return phase == Phase.PLAYING || phase == Phase.COUNTDOWN;
    }

    private void launch(boolean incoming, int amount) {
        arena.attack(incoming, amount);
        audio.play(FIRE);
        Timer impact = new Timer(610, e -> {
            impacts.remove(e.getSource());
            if (inRound()) {
                arena.impact(incoming);
                audio.play(HIT);
            }
        });
        impacts.add(impact);
        impact.setRepeats(false);
        impact.start();
    }

    // 두 경로 모두 판을 한 번만 고정한다. 연출은 확정한 결과만 읽는다.
    private void lock(boolean hard) {
        Piece piece = myBoard.getCurrentPiece();
        if (phase != Phase.PLAYING || piece == null) return;
        int x = myBoard.getPieceX(), y = myBoard.getPieceY();
        int pending = myBoard.getPendingGarbage();
        int cleared = hard ? myBoard.hardDrop() : myBoard.lockPiece();
        arena.lock(piece, x, y, myBoard.getPieceY(), cleared, myBoard.getClearedRows(), hard, pending);
        audio.play(hard ? DROP : LOCK);
        chain = cleared == 0 ? 0 : chain + 1;
        if (cleared > 0) audio.play(chain > 1 ? CHAIN : CLEAR);
        if (!local) {
            int attack = Board.attackFor(cleared);
            if (attack > 0) {
                client.send("/ATTACK " + playerId + " " + attack);
                launch(false, attack);
            }
            client.send("/BOARD " + playerId + " " + myBoard.getScore() + " " + myBoard.encode());
        }
        spawnNextPiece();
        myView.repaint();
    }

    private JPanel strip(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }
    private JToggleButton toggle(String title, java.util.function.Consumer<Boolean> callback) {
        JToggleButton button = new JToggleButton(title, true);
        Art.button(button, CYAN);
        button.addActionListener(e -> {
            callback.accept(button.isSelected());
            button.setText(title + (button.isSelected() ? "" : " ×"));
        });
        return button;
    }

    public GameFrame() {
        setTitle("ORBIT DROP");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout());
        getContentPane().setBackground(NIGHT);
        JPanel header = strip(new BorderLayout(8,0));
        header.setBorder(BorderFactory.createEmptyBorder(6,14,6,12));
        JLabel logo = new JLabel("ORBIT DROP");
        logo.setFont(display(20));
        logo.setBorder(BorderFactory.createEmptyBorder(0,0,0,8));
        logo.setForeground(CYAN);
        header.add(logo,BorderLayout.WEST);
        statusLabel.setFont(font(13));
        statusLabel.setForeground(ICE);
        header.add(statusLabel,BorderLayout.CENTER);
        JPanel options = strip(new FlowLayout(FlowLayout.RIGHT,5,0));
        recordLabel.setFont(font(13));
        recordLabel.setForeground(GOLD);
        recordLabel.setBorder(BorderFactory.createEmptyBorder(0,0,0,6));
        options.add(recordLabel);
        options.add(toggle("BGM", audio::music));
        options.add(toggle("효과음", audio::sound));
        Art.button(rematchButton,GOLD);
        options.add(rematchButton);
        header.add(options,BorderLayout.EAST);
        add(header,BorderLayout.NORTH);
        add(arena,BorderLayout.CENTER);
        rematchButton.setEnabled(false);
        rematchButton.setFocusable(false);
        rematchButton.addActionListener(e -> {
            if (local) { startTest(); return; }
            if (phase != Phase.FINISHED || !rematchButton.isEnabled()) return;
            rematchButton.setEnabled(false);
            client.send("/REMATCH");
            statusLabel.setText(resultText + " · 상대 동의 대기 중");
        });
        JPanel chatPanel = strip(new BorderLayout(0,5));
        chatPanel.setBorder(BorderFactory.createEmptyBorder(4,16,10,16));
        JLabel keys = new JLabel("← →  이동     ↑  회전     ↓  내리기     SPACE  즉시 고정     C  보관     G  고스트     ENTER  채팅", SwingConstants.CENTER);
        keys.setForeground(DIM);
        keys.setFont(font(12));
        chatPanel.add(keys,BorderLayout.NORTH);
        chatArea.setRows(2);
        chatArea.setMargin(new Insets(0,0,0,0));
        chatArea.setEditable(false);
        chatArea.setFocusable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setForeground(ICE);
        chatArea.setBackground(PANEL);
        chatArea.setFont(font(12));
        chatArea.setBorder(BorderFactory.createEmptyBorder(3,9,3,9));
        JScrollPane log = new JScrollPane(chatArea);
        log.setBorder(null);
        log.setPreferredSize(new Dimension(320,46));
        log.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER);
        log.addMouseWheelListener(e -> {
            JScrollBar bar = log.getVerticalScrollBar();
            bar.setValue(bar.getValue() + e.getWheelRotation() * chatArea.getFontMetrics(chatArea.getFont()).getHeight());
        });
        chatPanel.add(log,BorderLayout.CENTER);
        JPanel inputPanel = strip(new BorderLayout(7,0));
        chatInput.setCaretColor(CYAN);
        chatInput.setFont(font(13));
        chatInput.setForeground(ICE);
        chatInput.setBackground(PANEL);
        chatInput.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x344A79)),
                BorderFactory.createEmptyBorder(3,10,3,10)));
        inputPanel.add(chatInput,BorderLayout.CENTER);
        chatButtons.setOpaque(false);
        Art.button(sendButton,CYAN);
        chatButtons.add(sendButton);
        for (String emoticon : new String[] {"^^", "ㅠㅠ", "GG"}) {
            JButton button = new JButton(emoticon);
            Art.button(button,DIM);
            button.addActionListener(e -> {
                chatInput.replaceSelection(emoticon);
                chatInput.requestFocusInWindow();
            });
            chatButtons.add(button);
        }
        inputPanel.add(chatButtons, BorderLayout.EAST);
        // 빠른 문장 전송은 입력 중인 초안을 덮어쓰지 않는다.
        for (String phrase : new String[] {"반가워요!", "한 판 더!"}) {
            JButton shortcut = new JButton(phrase);
            Art.button(shortcut, GOLD);
            shortcut.addActionListener(e -> {
                postChat(phrase);
                myView.requestFocusInWindow();
            });
            chatButtons.add(shortcut);
        }
        chatInput.addActionListener(e -> sendChat());
        sendButton.addActionListener(e -> sendChat());

        setChatEnabled(false);
        chatPanel.add(inputPanel, BorderLayout.SOUTH);
        add(chatPanel, BorderLayout.SOUTH);

        timer = new Timer(500, e -> {
            if (phase != Phase.PLAYING) return;
            if (!myBoard.move(0, 1)) lock(false);
            myView.repaint();
        });
        animation = new Timer(25, e -> {
            if (phase == Phase.COUNTDOWN) advanceCountdown();
            if (isShowing() && (getExtendedState() & ICONIFIED) == 0) arena.tick();
        });
        animation.start();
        myView.setFocusable(true);
        bindGameKey(KeyEvent.VK_LEFT, "moveLeft", () -> movePiece(-1,0));
        bindGameKey(KeyEvent.VK_RIGHT, "moveRight", () -> movePiece(1,0));
        bindGameKey(KeyEvent.VK_UP, "rotate", () -> { if (myBoard.rotate()) audio.play(ROTATE); });
        bindGameKey(KeyEvent.VK_DOWN, "moveDown", () -> movePiece(0,1));
        bindGameKey(KeyEvent.VK_SPACE, "hardDrop", () -> lock(true));
        bindGameKey(KeyEvent.VK_C, "hold", this::hold);
        bindGameKey(KeyEvent.VK_G, "ghost", arena::toggleGhost);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "chat");
        getRootPane().getActionMap().put("chat", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) {
                if (chatInput.isEnabled() && !chatInput.isFocusOwner()) chatInput.requestFocusInWindow();
            }
        });
        pack();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setMinimumSize(new Dimension(Math.min(700,screen.width),Math.min(580,screen.height)));
        setSize(Math.min(getWidth(),screen.width),Math.min(getHeight(),screen.height));
        setLocationRelativeTo(null);
    }

    private void movePiece(int x, int y) {
        if (myBoard.move(x,y)) audio.play(MOVE);
    }

    private void hold() {
        Piece replacement = pieces.hold(myBoard.getCurrentPiece());
        if (replacement == null) return;
        audio.play(HOLD);
        arena.hold();
        spawn(replacement);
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
        for (Timer hit : impacts) hit.stop();
        impacts.clear();
        rematchButton.setEnabled(false);
        statusLabel.setText(status);
        if (next == Phase.DISCONNECTED) arena.banner("OFFLINE", DIM);
        if (next == Phase.WAITING) arena.banner("WAITING", DIM);
        if (next == Phase.AWAITING_RESULT) arena.banner("FINISH", GOLD);
    }

    private void startRound(String status) {
        timer.stop();
        myBoard.reset();
        opponentBoard.reset();
        opponentScoreLabel.setText("점수: 0");
        phase = Phase.COUNTDOWN;
        chain = 0;
        rematchButton.setEnabled(false);
        resultText = null;
        statusLabel.setText(status);
        pieces.reset();
        arena.round(local ? "PLAYER" : nickname, local ? "연습 모드" : opponent);
        spawnNextPiece();
        countdownStart = System.nanoTime();
        countdown = 4;
        advanceCountdown();
        myView.requestFocusInWindow();
    }

    private void advanceCountdown() {
        int number = 3 - (int)((System.nanoTime() - countdownStart) / 700_000_000L);
        if (number == countdown) return;
        countdown = number;
        if (number > 0) {
            arena.countdown(number);
            audio.play(COUNT);
            return;
        }
        phase = Phase.PLAYING;
        arena.banner("GO!", CYAN);
        audio.play(GO);
        timer.start();
    }

    private void spawnNextPiece() {
        spawn(pieces.next());
    }

    private void spawn(Piece incoming) {
        myScoreLabel.setText("점수: " + myBoard.getScore());
        if (myBoard.isToppedOut() || !myBoard.spawn(incoming)) {
            nextLabel.setText("NEXT: -");
            if (local) {
                stop(Phase.WAITING, "로컬 테스트 종료");
                arena.banner("FINISH", GOLD);
                rematchButton.setEnabled(true);
                audio.play(LOSE);
            } else {
                stop(Phase.AWAITING_RESULT, "결과를 기다리는 중");
                client.send("/GAMEOVER " + playerId);
            }
            return;
        }
        nextPiece = pieces.peek();
        nextLabel.setText("NEXT: " + "IOTSZJL".charAt(nextPiece.getType() - 1));
    }

    private void setChatEnabled(boolean enabled) {
        chatInput.setEnabled(enabled);
        for (var button : chatButtons.getComponents()) button.setEnabled(enabled);
    }

    private void sendChat() {
        String message = chatInput.getText().replace('\r', ' ').replace('\n', ' ');
        if (!chatInput.isEnabled()) return;
        if (message.isBlank()) {
            chatInput.setText("");
            myView.requestFocusInWindow();
            return;
        }
        if (postChat(message)) chatInput.setText("");
        myView.requestFocusInWindow();
    }

    private boolean postChat(String message) {
        if (!local && opponent == null) {
            statusLabel.setText("상대가 입장한 뒤 채팅을 보낼 수 있습니다");
            return false;
        }
        if (!local) client.send(Protocol.chatLine(nickname, message));
        appendChat("나", message);
        return true;
    }

    private void appendChat(String from, String message) {
        audio.play(CHAT);
        chatArea.append(from + ": " + message + "\n");
        chatArea.setCaretPosition(chatArea.getDocument().getLength() - 1);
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
