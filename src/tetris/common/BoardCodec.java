package tetris.common;

/** Row-major fixed cells only; shared by the server and client. */
public final class BoardCodec {
    private BoardCodec() { }

    public static String encode(int[][] cells) {
        if (cells == null || cells.length != 20) throw new IllegalArgumentException("board rows");
        StringBuilder text = new StringBuilder(200);
        for (int[] row : cells) {
            if (row == null || row.length != 10) throw new IllegalArgumentException("board columns");
            for (int value : row) {
                if (value < 0 || value > 8) throw new IllegalArgumentException("board cell");
                text.append((char) ('0' + value));
            }
        }
        return text.toString();
    }

    public static int[][] decode(String text) {
        if (text == null || text.length() != 200) throw new IllegalArgumentException("board length");
        int[][] cells = new int[20][10];
        for (int i = 0; i < 200; i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '8') throw new IllegalArgumentException("board character");
            cells[i / 10][i % 10] = c - '0';
        }
        return cells;
    }

    public static int number(String text) {
        if (text == null || !text.matches("[0-9]+")) throw new IllegalArgumentException("number format");
        return Integer.parseInt(text);
    }

    public record Message(int playerId, int score, String cells) { }

    public static Message parse(String body) {
        String[] fields = body.split(" ", -1);
        if (fields.length != 3) throw new IllegalArgumentException("board fields");
        int id = number(fields[0]);
        int score = number(fields[1]);
        decode(fields[2]);
        return new Message(id, score, fields[2]);
    }
}
