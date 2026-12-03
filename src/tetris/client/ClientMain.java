package tetris.client;

import javax.swing.*;
import tetris.common.Protocol;
import tetris.ui.GameFrame;

/** Arguments: [host] [port] [nickname]. */
public class ClientMain {
    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : Protocol.DEFAULT_HOST;
        int port = args.length > 1 ? Integer.parseInt(args[1]) : Protocol.DEFAULT_PORT;
        SwingUtilities.invokeLater(() -> {
            String name = args.length > 2 ? args[2] : JOptionPane.showInputDialog(null, "닉네임");
            if (name == null) return;
            GameFrame frame = new GameFrame();
            frame.setVisible(true);
            frame.connect(host, port, name);
        });
    }
}
