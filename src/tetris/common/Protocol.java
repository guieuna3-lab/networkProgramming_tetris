package tetris.common;

/**
 * 서버와 클라이언트가 함께 사용하는 통신 관련 상수.
 */
public final class Protocol {

    /** 기본 서버 주소 (로컬 테스트용) */
    public static final String DEFAULT_HOST = "localhost";

    /** 기본 서버 포트 */
    public static final int DEFAULT_PORT = 5000;

    /** 한 게임에 참여하는 플레이어 수 */
    public static final int MAX_PLAYERS = 2;

    public static int parsePort(String text) {
        try {
            int port = Integer.parseInt(text.strip());
            if (port >= 1 && port <= 65535) return port;
        } catch (NumberFormatException ignored) {
            // 숫자가 아닌 경우에도 같은 입력 안내를 표시한다.
        }
        throw new IllegalArgumentException("포트는 1에서 65535 사이의 숫자로 입력하세요.");
    }

    public record Attack(int playerId, int lines) { }

    public static Attack parseAttack(String body) {
        String[] fields = body.split(" ", -1);
        if (fields.length != 2) throw new IllegalArgumentException("공격 형식");
        int id = BoardCodec.number(fields[0]);
        int lines = BoardCodec.number(fields[1]);
        if (id < 1 || lines < 1 || lines > 4) throw new IllegalArgumentException("공격 범위");
        return new Attack(id, lines);
    }

    public static String chatLine(String name, String text) {
        return "/CHAT " + name + " " + text.replace('\r', ' ').replace('\n', ' ');
    }

    private Protocol() {
    }
}
