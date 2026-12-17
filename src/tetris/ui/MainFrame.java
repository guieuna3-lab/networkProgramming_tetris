package tetris.ui;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.SwingConstants;

/**
 * 초기 화면 설계 때 사용한 상태 표시 창. 대전은 GameFrame에서 실행한다.
 */
public class MainFrame extends JFrame {

    public MainFrame(String statusText) {
        super("Network Programming Tetris");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(480, 320);
        setLocationRelativeTo(null);

        add(new JLabel(statusText, SwingConstants.CENTER));
    }
}
