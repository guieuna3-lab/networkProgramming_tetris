package tetris.test;

import java.util.Arrays;
import java.util.HashSet;
import tetris.game.*;
import tetris.ui.SoundDeck;
import static tetris.test.BoardSyncGuiTest.check;

public final class ArcadeTest {
    public static void main(String[] args) {
        Board b = new Board();
        b.getCells()[15][4] = 8;
        check(b.spawn(new Piece(1)) && b.rotate() && b.move(1,0), "rotate I");
        int y = b.landingY();
        check(y == 11 && b.getPieceY() == 0, "ghost is read-only");
        b.hardDrop();
        check(b.getPieceY() == y && b.getCells()[14][4] == 1, "landing matches hard drop");
        b.reset();
        for (int r : new int[]{0,1,13,17,19}) Arrays.fill(b.getCells()[r], 7);
        check(b.clearLines() == 5 && b.getClearedRows() == (3 | 1<<13 | 1<<17 | 1<<19),
                "original row coordinates for particles");
        check(b.clearLines() == 0 && b.getClearedRows() == 0, "mask reset");
        System.out.println("PASS ghost, hard drop and row coordinates");

        PieceQueue q = new PieceQueue();
        q.reset();
        for (int bag=0; bag<20; bag++) {
            var types = new HashSet<Integer>();
            for (int i=0; i<7; i++) {
                Piece p = q.peek();
                check(p == q.next(), "preview");
                types.add(p.getType());
            }
            check(types.size() == 7, "seven bag");
        }
        b.spawn(new Piece(1));
        b.rotate();
        Piece expected = q.peek();
        check(q.hold(b.getCurrentPiece()) == expected && q.hold(expected) == null, "one hold");
        Piece active = q.next();
        expected = q.peek();
        check(q.hold(active).getShape()[0].length == 4 && q.peek() == expected, "hold orientation and queue");
        q.reset();
        check(q.held() == null && q.available(), "reset");
        System.out.println("PASS 20 bags, preview, hold, swap, reset");

        int length = SoundDeck.RATE;
        float[] music = new float[length];
        SoundDeck.mixMusic(music,0);
        check(energy(music) > 0, "music");
        float[] repeat = new float[length];
        SoundDeck.mixMusic(repeat,length*16);
        check(Arrays.equals(music,repeat), "loop");
        byte[] pcm = new byte[2*length];
        for (SoundDeck.Cue cue : SoundDeck.Cue.values()) {
            float[] effect = new float[length];
            SoundDeck.mixCue(effect,100,cue);
            SoundDeck.pcm(effect,pcm);
            check(energy(effect) > 0 && !Arrays.equals(pcm,new byte[pcm.length]), "effect " + cue);
        }
        System.out.println("PASS looping music and " + SoundDeck.Cue.values().length + " PCM effects");
    }

    private static double energy(float[] signal) {
        double power = 0;
        for (float level : signal) power += level*level;
        return power;
    }
}
