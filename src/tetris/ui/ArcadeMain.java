package tetris.ui;

import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.util.concurrent.ThreadLocalRandom;
import javax.swing.*;
import tetris.client.HostedMatch;
import tetris.common.Protocol;
import static tetris.ui.Art.*;

/** 실행 메뉴. 연습과 네트워크 대전 모두 GameFrame과 동일한 TCP 경로를 거친다. */
public final class ArcadeMain extends JFrame {
    private enum Mode { NORMAL, FAST, HOST, JOIN }
    private final JTextField player = input("PILOT" + ThreadLocalRandom.current().nextInt(100,1000));
    private final JTextField address = input("127.0.0.1");
    private final JTextField port = input(Integer.toString(Protocol.DEFAULT_PORT));
    private final JLabel message = new JLabel("", SwingConstants.CENTER);
    private final JButton normal = choice("보통", CYAN, Mode.NORMAL);
    private final JButton fast = choice("빠르게", PINK, Mode.FAST);
    private final JButton host = choice("방 만들기", GOLD, Mode.HOST);
    private final JButton join = choice("참가하기", CYAN, Mode.JOIN);
    private GameFrame game;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ArcadeMain().setVisible(true));
    }

    public ArcadeMain() {
        super("ORBIT DROP  ·  플레이");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JPanel menu = new JPanel(null) {
            private final BufferedImage bg = sky(560,540);
            @Override protected void paintComponent(Graphics source) {
                Graphics2D g = smooth(source);
                g.drawImage(bg,0,0,null);
                orbit(g,108,73,29,CYAN,new Color(0x5845F4));
                center(g,"ORBIT DROP",310,91,display(42),new Color(0x603DE5));
                center(g,"ORBIT DROP",308,86,display(42),ICE);
                center(g,"N E T W O R K     B A T T L E",308,111,display(12),CYAN);
                g.setColor(alpha(NIGHT,225));
                g.fillRoundRect(54,140,452,347,28,28);
                g.setColor(alpha(DIM,96));
                g.drawRoundRect(54,140,452,347,28,28);
                g.drawLine(82,305,478,305);
                g.setFont(font(14));
                g.setColor(ICE);
                g.drawString("닉네임",82,184);
                g.drawString("CPU 대전",82,229);
                g.drawString("네트워크 대전",82,334);
                g.setFont(font(12));
                g.setColor(DIM);
                g.drawString("혼자 바로 시작하기",166,228);
                g.drawString("서버 주소",82,360);
                g.drawString("포트",372,360);
                center(g,"방을 만들 때는 포트만 사용합니다. 참가자는 방장의 IP를 입력하세요.",280,515,font(12),ICE);
                g.dispose();
            }
        };
        menu.setPreferredSize(new Dimension(560,540));
        setContentPane(menu);
        addAt(player,166,159,312,36);
        addAt(normal,82,244,192,42);
        addAt(fast,286,244,192,42);
        addAt(address,82,369,278,34);
        addAt(port,372,369,106,34);
        addAt(host,82,417,192,43);
        addAt(join,286,417,192,43);
        message.setForeground(GOLD);
        message.setFont(font(12));
        addAt(message,60,117,440,22);
        getRootPane().setDefaultButton(normal);
        player.addActionListener(e -> normal.doClick());
        address.addActionListener(e -> join.doClick());
        port.addActionListener(e -> join.doClick());
        pack();
        setResizable(false);
        setLocationRelativeTo(null);
        player.selectAll();
    }

    private void addAt(Component c,int x,int y,int w,int h) {
        c.setBounds(x,y,w,h);
        add(c);
    }
    private static JTextField input(String value) {
        JTextField field = new JTextField(value);
        field.setFont(font(14));
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x415782)),
                BorderFactory.createEmptyBorder(0,10,0,10)));
        field.setForeground(ICE);
        field.setCaretColor(CYAN);
        field.setBackground(PANEL);
        return field;
    }
    private JButton choice(String text, Color color, Mode mode) {
        JButton b = new JButton(text);
        Art.button(b,color);
        b.setFont(font(15));
        b.addActionListener(e -> start(mode));
        return b;
    }
    private void start(Mode mode) {
        String name = player.getText().strip();
        if (name.isBlank() || name.codePoints().anyMatch(c -> Character.isWhitespace(c)
                || Character.isSpaceChar(c) || Character.isISOControl(c))) {
            message.setText("공백 없이 닉네임을 입력하세요.");
            return;
        }
        boolean practice = mode == Mode.NORMAL || mode == Mode.FAST;
        String ip = mode == Mode.JOIN ? address.getText().strip() : "127.0.0.1";
        if (ip.isEmpty()) {
            message.setText("참가할 서버의 주소를 입력하세요.");
            return;
        }
        final int number;
        try {
            number = practice ? 0 : Integer.parseInt(port.getText().strip());
            if (!practice && (number < 1 || number > 65535)) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            message.setText("포트는 1에서 65535 사이의 숫자로 입력하세요.");
            return;
        }
        message.setText("경기를 준비하고 있습니다.");
        for (Component c : getContentPane().getComponents()) if (c != message) c.setEnabled(false);
        new SwingWorker<HostedMatch,Void>() {
            @Override protected HostedMatch doInBackground() throws Exception {
                return mode == Mode.JOIN ? null : new HostedMatch(number,practice,mode == Mode.FAST,name);
            }
            @Override protected void done() {
                for (Component c : getContentPane().getComponents()) c.setEnabled(true);
                final HostedMatch server;
                try { server = get(); }
                catch (Exception ex) {
                    message.setText("서버를 열 수 없습니다. 다른 포트를 선택해 주세요.");
                    return;
                }
                if (!isDisplayable()) {
                    if (server != null) server.close();
                    return;
                }
                message.setText("");
                game = new GameFrame();
                game.addWindowListener(new WindowAdapter() {
                    @Override public void windowClosed(WindowEvent e) {
                        if (server != null) server.close();
                        game = null;
                        if (isDisplayable()) setVisible(true);
                    }
                });
                setVisible(false);
                game.setVisible(true);
                game.connect(ip,server == null ? number : server.port(),name);
            }
        }.execute();
    }
}
