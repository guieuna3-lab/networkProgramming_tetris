package tetris.game;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 일곱 종류를 한 번씩 섞는다. 보관한 블록은 교환할 때 기본 방향으로 돌아온다. */
public final class PieceQueue {
    private final ArrayDeque<Piece> queue = new ArrayDeque<>();
    private Piece held;
    private boolean used;

    public void reset() {
        queue.clear();
        held = null;
        used = false;
        refill();
    }

    private void refill() {
        List<Integer> types = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6, 7));
        Collections.shuffle(types);
        for (int type : types) queue.add(new Piece(type));
    }

    public Piece peek() { return queue.peek(); }
    public Piece held() { return held; }
    public boolean available() { return !used; }

    public Piece next() {
        used = false;
        Piece next = queue.remove();
        if (queue.isEmpty()) refill();
        return next;
    }

    public Piece hold(Piece current) {
        if (current == null || used) return null;
        Piece replacement = held == null ? next() : held;
        held = new Piece(current.getType());
        used = true;
        return replacement;
    }
}
