package tetris.test;

import java.util.Arrays;

import tetris.game.Board;
import tetris.game.Piece;

public class Week12Test {

    public static void main(String[] args) {
        if (args.length != 1) {
            throw new IllegalArgumentException("실행 인수로 5.1 또는 5.2를 입력하세요.");
        }

        switch (args[0]) {
            case "5.1" -> testAdjacentLines();
            case "5.2" -> testRightWallRotation();
            default -> throw new IllegalArgumentException("실행 인수로 5.1 또는 5.2를 입력하세요.");
        }
    }

    private static void testAdjacentLines() {
        Board board = new Board();
        int[][] cells = board.getCells();
        Arrays.fill(cells[17], 1);
        Arrays.fill(cells[18], 1);

        System.out.println("[5.1] 배열 인덱스 17, 18번 줄을 모두 채운 게임판");
        int cleared = board.clearLines();
        System.out.println("제거된 줄 수: " + cleared);
        System.out.println("제거 후 18번 줄: " + Arrays.toString(cells[18]));
        if (cleared != 2 || !Arrays.equals(cells[18], new int[cells[18].length])) {
            throw new AssertionError("17, 18번 줄이 모두 제거되어야 합니다.");
        }
    }

    private static void testRightWallRotation() {
        Board board = new Board();
        board.spawn(new Piece(1));
        board.rotate();
        while (board.move(1, 0)) {
            // 세로 I 블록을 오른쪽 벽까지 이동
        }
        while (board.move(0, 1)) {
            // 고정하기 전에 바닥까지 이동
        }

        System.out.printf("[5.2] 오른쪽 벽의 세로 I 블록 (x=%d, y=%d)%n",
            board.getPieceX(), board.getPieceY());
        Piece verticalPiece = board.getCurrentPiece();
        int wallX = board.getPieceX();
        int bottomY = board.getPieceY();
        boolean rotated = board.rotate();
        System.out.println("가로 회전 성공: " + rotated);
        if (rotated || board.getCurrentPiece() != verticalPiece
                || board.getPieceX() != wallX || board.getPieceY() != bottomY) {
            throw new AssertionError("회전이 불가능하면 세로 블록과 좌표를 유지해야 합니다.");
        }

        int cleared = board.lockPiece();
        System.out.println("고정 결과 (제거된 줄 수): " + cleared);
        for (int row = bottomY; row < bottomY + verticalPiece.getShape().length; row++) {
            if (board.getCells()[row][wallX] != verticalPiece.getType()) {
                throw new AssertionError("오른쪽 벽에 세로 I 블록이 고정되어야 합니다.");
            }
        }
        System.out.println("오른쪽 벽에 세로 I 블록 고정 완료");
    }
}
