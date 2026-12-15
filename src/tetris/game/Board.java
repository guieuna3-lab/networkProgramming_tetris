
package tetris.game;

import java.util.Arrays;
import java.util.Random;

public class Board {

    public String encode() {
        return tetris.common.BoardCodec.encode(cells);
    }

    public static int[][] decode(String text) {
        return tetris.common.BoardCodec.decode(text);
    }

    public void reset() {
        for (int[] row : cells) Arrays.fill(row, 0);
        currentPiece = null;
        pieceX = pieceY = 0;
        score = 0;
        pendingGarbage = 0;
        toppedOut = false;
        clearedRows = 0;
    }

    private static final int[] LINE_SCORES = {0, 100, 300, 500, 800};
    private static final int[] ROTATION_OFFSETS = {0, -1, 1};
    private static final int GARBAGE_CELL = 8;

    private final int[][] cells = new int[20][10];
    private final Random garbageRandom = new Random();

    private Piece currentPiece;
    private int pieceX;
    private int pieceY;
    private int score;
    private int pendingGarbage;
    private boolean toppedOut;
    // 비트 n은 이번 고정 직전 화면의 n번째 줄이다. 줄을 당긴 뒤에도 연출 위치를 보존한다.
    private int clearedRows;

    public int getClearedRows() { return clearedRows; }

    public int landingY() {
        int y = pieceY;
        if (currentPiece != null) {
            while (canPlace(currentPiece.getShape(), pieceX, y + 1)) y++;
        }
        return y;
    }

    // 새로운 블록 생성
    public boolean spawn(Piece piece) {
        if (toppedOut) return false;
        int[][] shape = piece.getShape();
        int newX = (cells[0].length - shape[0].length) / 2;
        if (!canPlace(shape, newX, 0)) {
            currentPiece = null;
            return false;
        }

        currentPiece = piece;
        pieceX = newX;
        pieceY = 0;
        return true;
    }

    // 모양의 채워진 칸이 게임판 안에 있고 비어 있는지 확인
    public boolean canPlace(int[][] shape, int x, int y) {
        for (int r = 0; r < shape.length; r++) {
            for (int c = 0; c < shape[r].length; c++) {
                if (shape[r][c] == 0) {
                    continue;
                }

                int boardX = x + c;
                int boardY = y + r;
                if (boardX < 0 || boardX >= cells[0].length
                        || boardY < 0 || boardY >= cells.length
                        || cells[boardY][boardX] != 0) {
                    return false;
                }
            }
        }
        return true;
    }

    // 블록 이동
    public boolean move(int dx, int dy) {
        if (currentPiece == null) {
            return false;
        }

        int[][] shape = currentPiece.getShape();
        int newX = pieceX + dx;
        int newY = pieceY + dy;
        if (!canPlace(shape, newX, newY)) {
            return false;
        }

        pieceX = newX;
        pieceY = newY;
        return true;
    }

    public boolean rotate() {
        if (currentPiece == null) {
            return false;
        }

        int[][] rotated = Piece.rotateCW(currentPiece.getShape());
        for (int offset : ROTATION_OFFSETS) {
            int newX = pieceX + offset;
            if (canPlace(rotated, newX, pieceY)) {
                currentPiece = new Piece(currentPiece.getType(), rotated);
                pieceX = newX;
                return true;
            }
        }
        return false;
    }

    public int lockPiece() {
        if (currentPiece == null) {
            return 0;
        }

        int[][] shape = currentPiece.getShape();
        for (int r = 0; r < shape.length; r++) {
            for (int c = 0; c < shape[r].length; c++) {
                if (shape[r][c] != 0) {
                    cells[pieceY + r][pieceX + c] = currentPiece.getType();
                }
            }
        }

        currentPiece = null;
        int cleared = clearLines();
        score += LINE_SCORES[Math.min(cleared, LINE_SCORES.length - 1)];
        applyGarbage(pendingGarbage);
        pendingGarbage = 0;
        return cleared;
    }

    public int clearLines() {
        int cleared = 0;
        clearedRows = 0;
        for (int r = cells.length - 1; r >= 0; r--) {
            boolean full = true;
            for (int cell : cells[r]) {
                if (cell == 0) {
                    full = false;
                    break;
                }
            }
            if (!full) {
                continue;
            }

            clearedRows |= 1 << (r - cleared);
            for (int row = r; row > 0; row--) {
                System.arraycopy(cells[row - 1], 0, cells[row], 0, cells[row].length);
            }
            Arrays.fill(cells[0], 0);
            cleared++;
            // 위에서 내려온 줄을 같은 위치에서 다시 검사
            r++;
        }
        return cleared;
    }

    public static int attackFor(int lines) {
        return switch (lines) {
            case 2 -> 1;
            case 3 -> 2;
            case 4 -> 4;
            default -> 0;
        };
    }

    public void applyGarbage(int n) {
        if (n <= 0) return;
        // 20줄을 초과하면 첫 방해 줄도 밀려난다. 마지막 20줄만 그리되 패배를 기록한다.
        if (n > cells.length) toppedOut = true;
        int shift = Math.min(n, cells.length);
        for (int r = 0; r < shift; r++) {
            for (int value : cells[r]) {
                if (value != 0) toppedOut = true;
            }
        }
        int[] bottom = cells[cells.length - 1];
        for (int row = 0; row < cells.length - shift; row++) {
            System.arraycopy(cells[row + shift], 0, cells[row], 0, bottom.length);
        }
        for (int row = cells.length - shift; row < cells.length; row++) {
            Arrays.fill(cells[row], GARBAGE_CELL);
            cells[row][garbageRandom.nextInt(bottom.length)] = 0;
        }
    }

    public void receiveAttack(int n) {
        if (n > 0 && !toppedOut) {
            // 높이+1은 적용 시 무조건 상단 초과를 뜻한다. 더해도 결과가 같으므로 오버플로를 막는다.
            pendingGarbage = (int) Math.min(cells.length + 1, (long) pendingGarbage + n);
        }
    }

    public boolean isToppedOut() { return toppedOut; }
    public int getPendingGarbage() { return pendingGarbage; }

    public int hardDrop() {
        pieceY = landingY();
        return lockPiece();
    }

    public int getScore() {
        return score;
    }

    public int[][] getCells() {
        return cells;
    }

    public Piece getCurrentPiece() {
        return currentPiece;
    }

    public int getPieceX() {
        return pieceX;
    }

    public int getPieceY() {
        return pieceY;
    }
}
