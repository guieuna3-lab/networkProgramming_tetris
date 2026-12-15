package tetris.test;

import java.util.List;
import tetris.common.Protocol;
import tetris.game.Board;
import tetris.game.Piece;
import tetris.test.BoardSyncTest.Peer;
import static tetris.test.BoardSyncTest.check;

public class AttackChatTest {
    public static void main(String[] args) throws Exception {
        Board board = new Board();
        board.getCells()[0][0] = 1;
        board.spawn(new Piece(2));
        board.receiveAttack(1);
        check(!board.isToppedOut(), "공격 즉시 적용");
        board.hardDrop();
        check(board.isToppedOut() && board.getPendingGarbage() == 0, "상단 초과 누락");
        board.reset();
        check(!board.isToppedOut() && board.getPieceY() == 0 && board.spawn(new Piece(1)), "초기화");
        board.receiveAttack(4);
        board.receiveAttack(Integer.MAX_VALUE);
        board.hardDrop();
        check(board.isToppedOut(), "누적량 오버플로");
        check(Protocol.chatLine("가", "a\r\n/CHAT 나 b").equals("/CHAT 가 a  /CHAT 나 b"), "줄바꿈");
        System.out.println("PASS top out, bounded accumulation, reset and chat line breaks");

        try (TestServer server = new TestServer("attack");
             Peer a = new Peer(server.port); Peer b = new Peer(server.port);
             Peer c = new Peer(server.port); Peer d = new Peer(server.port)) {
            int id = a.join("현빈");
            int bid = b.join("수민");
            a.expect("/START 수민"); b.expect("/START 현빈");
            c.join("다른방"); c.quiet();
            d.join("상대"); c.expect("/START 상대"); d.expect("/START 다른방");
            for (String bad : List.of("0", "-1", "5", "+1", "a", "2 3", "2147483648", ""))
                a.send("/ATTACK " + id + " " + bad);
            a.send("/ATTACK " + bid + " 1");
            a.send("/CHAT 수민 위조");
            a.send("/CHAT 현빈   ");
            for (int n = 1; n <= 4; n++) {
                String line = "/ATTACK " + id + " " + n;
                a.send(line); b.expect(line);
                System.out.println("PASS 현빈 -> 수민 " + line);
            }
            String chat = "/CHAT 수민 한 판 더!  a|b / c  ^^ ";
            b.send(chat); a.expect(chat);
            a.quiet(); b.quiet(); c.quiet(); d.quiet();
            System.out.println("PASS exact chat, invalid input recovery, no echo or cross-room delivery");
        }
    }
}
