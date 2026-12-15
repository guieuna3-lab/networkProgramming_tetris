
package tetris.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;

import javax.swing.JPanel;

import tetris.game.Board;
import tetris.game.Piece;

public class BoardView extends JPanel {

    private final Board board;
    private final int cellSize;

    private static final Color[] COLORS = {
        Color.BLACK,
        Color.CYAN,
        Color.YELLOW,
        Color.MAGENTA,
        Color.GREEN,
        Color.RED,
        Color.BLUE,
        Color.ORANGE,
        Color.GRAY
    };

    public BoardView(Board board, int cellSize) {
        this.board = board;
        this.cellSize = cellSize;

        setPreferredSize(new Dimension(10 * cellSize, 20 * cellSize));
        setBackground(Color.BLACK);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        int[][] cells = board.getCells();

        // 게임판에 저장된 블록 그리기
        for (int y = 0; y < 20; y++) {
            for (int x = 0; x < 10; x++) {
                drawCell(g, x, y, cells[y][x]);
            }
        }

        // 현재 떨어지는 블록 그리기
        Piece piece = board.getCurrentPiece();

        if (piece != null) {
            int[][] shape = piece.getShape();

            for (int y = 0; y < shape.length; y++) {
                for (int x = 0; x < shape[y].length; x++) {
                    if (shape[y][x] != 0) {
                        drawCell(g,
                            board.getPieceX() + x,
                            board.getPieceY() + y,
                            piece.getType());
                    }
                }
            }
        }
    }

    /** 다음 블록도 게임판과 같은 색과 초기 모양으로 표시한다. */
    static javax.swing.Icon preview(Piece piece) {
        int[][] shape = piece.getShape();
        return new javax.swing.Icon() {
            public int getIconWidth() { return shape[0].length * 14; }
            public int getIconHeight() { return shape.length * 14; }
            public void paintIcon(java.awt.Component c, Graphics g, int x, int y) {
                for (int row = 0; row < shape.length; row++) {
                    for (int col = 0; col < shape[row].length; col++) {
                        if (shape[row][col] == 0) continue;
                        int px = x + col * 14, py = y + row * 14;
                        g.setColor(COLORS[piece.getType()]);
                        g.fillRect(px, py, 14, 14);
                        g.setColor(Color.DARK_GRAY);
                        g.drawRect(px, py, 13, 13);
                    }
                }
            }
        };
    }

    private void drawCell(Graphics g, int x, int y, int type) {
        int px = x * cellSize;
        int py = y * cellSize;

        g.setColor(COLORS[type]);
        g.fillRect(px, py, cellSize, cellSize);

        g.setColor(Color.DARK_GRAY);
        g.drawRect(px, py, cellSize, cellSize);
    }
}
