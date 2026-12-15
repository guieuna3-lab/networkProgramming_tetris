package tetris.test;

import java.util.Arrays;

import tetris.game.Board;
import tetris.game.Piece;

public class Week13Test {

    public static void main(String[] args) {
        testAttackAmount();
        testDeferredGarbage();
        testLineScoreBeforeGarbage();
        testResetClearsPendingAttack();
    }

    private static void testAttackAmount() {
        int[] expected = {0, 0, 1, 2, 4};
        for (int lines = 0; lines < expected.length; lines++) {
            int attack = Board.attackFor(lines);
            if (attack != expected[lines]) {
                throw new AssertionError("공격량이 올바르지 않습니다.");
            }
            System.out.printf("제거 %d줄 → 방해 %d줄%n", lines, attack);
        }
    }

    private static void testDeferredGarbage() {
        Board board = new Board();
        int[][] cells = board.getCells();
        cells[17][4] = 2;
        if (!board.spawn(new Piece(2)) || !board.move(0, 15)) {
            throw new AssertionError("O 블록의 테스트 위치를 설정하지 못했습니다.");
        }

        System.out.println("\n[5.1 수정 후] O 블록 낙하 중 두 번에 걸쳐 방해 줄 2개 수신");
        System.out.println("표시: . 빈칸 / O 낙하 블록 / X 겹친 칸 / 2 고정 블록 / 8 방해 칸");
        String beforeAttack = board.encode();
        board.receiveAttack(1);
        board.receiveAttack(1);
        System.out.println("공격 수신 직후");
        int overlaps = printBoard(board);
        System.out.println("겹친 칸 수: " + overlaps);
        if (overlaps != 0 || !beforeAttack.equals(board.encode())) {
            throw new AssertionError("블록이 고정되기 전에는 방해 줄이 적용되면 안 됩니다.");
        }

        board.lockPiece();
        System.out.println("블록 고정 직후");
        printBoard(board);
        requireGarbageRows(board, 2);

        if (!board.spawn(new Piece(2))) {
            throw new AssertionError("다음 블록을 생성하지 못했습니다.");
        }
        board.lockPiece();
        if (cells[13][4] != 2 || cells[11][4] != 0) {
            throw new AssertionError("적용된 방해 줄이 다음 고정 때 다시 추가되면 안 됩니다.");
        }
    }

    private static void testLineScoreBeforeGarbage() {
        Board board = new Board();
        int[][] cells = board.getCells();
        for (int row = 18; row < 20; row++) {
            Arrays.fill(cells[row], 7);
            cells[row][4] = cells[row][5] = 0;
        }
        if (!board.spawn(new Piece(2))) {
            throw new AssertionError("점수 검증용 O 블록을 생성하지 못했습니다.");
        }
        board.receiveAttack(1);
        if (board.hardDrop() != 2 || board.getScore() != 300) {
            throw new AssertionError("방해 줄을 적용하기 전에 두 줄을 제거하고 300점을 더해야 합니다.");
        }
        System.out.println("\n[별도 검증] 두 줄 제거 후 방해 줄 1개 적용");
        requireGarbageRows(board, 1);
        System.out.println("두 줄 제거 점수: " + board.getScore());
    }

    private static void testResetClearsPendingAttack() {
        Board board = new Board();
        board.receiveAttack(2);
        board.reset();
        if (!board.spawn(new Piece(2)) || board.hardDrop() != 0 || board.encode().contains("8")) {
            throw new AssertionError("게임판을 초기화하면 대기 중인 방해 줄도 사라져야 합니다.");
        }
    }

    private static void requireGarbageRows(Board board, int lines) {
        int[][] cells = board.getCells();
        for (int row = cells.length - lines; row < cells.length; row++) {
            int holes = 0;
            int garbage = 0;
            for (int cell : cells[row]) {
                if (cell == 0) holes++;
                if (cell == 8) garbage++;
            }
            if (holes != 1 || garbage != 9) {
                throw new AssertionError("방해 줄마다 구멍이 한 칸 있어야 합니다.");
            }
            System.out.printf("%d번 줄: 방해 칸 %d개, 구멍 %d개%n", row, garbage, holes);
        }
    }

    private static int printBoard(Board board) {
        int[][] cells = board.getCells();
        Piece piece = board.getCurrentPiece();
        int[][] shape = piece == null ? null : piece.getShape();
        int overlaps = 0;
        for (int row = 13; row < cells.length; row++) {
            StringBuilder line = new StringBuilder();
            for (int col = 0; col < cells[row].length; col++) {
                int r = row - board.getPieceY();
                int c = col - board.getPieceX();
                boolean falling = shape != null && r >= 0 && r < shape.length
                    && c >= 0 && c < shape[r].length && shape[r][c] != 0;
                int cell = cells[row][col];
                if (falling && cell != 0) {
                    overlaps++;
                    line.append('X');
                } else if (falling) {
                    line.append('O');
                } else if (cell == 0) {
                    line.append('.');
                } else {
                    line.append(cell);
                }
            }
            System.out.printf("%02d %s%n", row, line);
        }
        return overlaps;
    }
}
