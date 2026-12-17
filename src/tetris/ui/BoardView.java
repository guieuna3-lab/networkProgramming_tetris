package tetris.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;
import tetris.game.Board;
import tetris.game.Piece;
import static tetris.ui.Art.*;

public class BoardView extends JPanel {
    private final Board board;
    private final Color accent;
    private static final Color[] COLORS = {NIGHT, new Color(0x26CFFF), new Color(0xFFCF37),
            new Color(0xBE6CFF),new Color(0x49E99A),new Color(0xFF496B),new Color(0x5277FF),
            new Color(0xFF9039),new Color(0x8999B4)};
    private static final BufferedImage[] TILES = new BufferedImage[9];
    private final BufferedImage grid = new BufferedImage(240,480,BufferedImage.TYPE_INT_RGB);
    private boolean ghost = true;
    private long hitAt;

    public BoardView(Board board, int cellSize) { this(board,cellSize,CYAN); }

    BoardView(Board board, int cellSize, Color accent) {
        this.board=board;
        this.accent=accent;
        setPreferredSize(new Dimension(10*cellSize,20*cellSize));
        Graphics2D g=grid.createGraphics();
        g.setPaint(new GradientPaint(0,0,new Color(0x070D22),0,480,new Color(0x101737)));
        g.fillRect(0,0,240,480);
        g.setColor(alpha(accent,18));
        for (int i=0;i<20;i++) {
            g.drawLine(0,24*i,240,24*i);
            if (i<10) g.drawLine(24*i,0,24*i,480);
        }
        g.setColor(alpha(accent,40));
        for (int j=1;j<20;j++) for (int i=1;i<10;i++) g.fillRect(i*24,j*24,1,1);
        g.dispose();
    }

    void ghost(boolean enabled) { ghost=enabled; }
    void impact() { hitAt=System.nanoTime(); }
    void resetEffects() { hitAt=0; }
    static Color color(int type) { return COLORS[type]; }

    private static BufferedImage gem(int type) {
        if (TILES[type]!=null) return TILES[type];
        BufferedImage tile=new BufferedImage(48,48,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=tile.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        Color c=COLORS[type];
        g.setColor(c.darker().darker());
        g.fillRoundRect(1,1,46,46,10,10);
        g.setPaint(new GradientPaint(0,2,c.brighter(),0,45,c.darker()));
        g.fillRoundRect(2,1,44,42,9,9);
        g.setPaint(new GradientPaint(0,7,c,0,41,c.darker()));
        g.fillRoundRect(6,7,36,34,6,6);
        g.setColor(new Color(255,255,255,92));
        g.fillPolygon(new int[]{4,43,38,10},new int[]{4,4,10,10},4);
        g.setColor(new Color(255,255,255,165));
        g.fillRoundRect(7,5,17,3,3,3);
        g.setColor(new Color(255,255,255,33));
        g.fillPolygon(new int[]{7,41,7},new int[]{10,10,33},3);
        g.setColor(alpha(Color.WHITE,116));
        g.drawRoundRect(2,2,43,42,8,8);
        if (type==8) {
            g.setColor(c.darker().darker());
            g.fillRoundRect(14,16,20,15,4,4);
            g.setColor(ICE);
            g.fillRect(18,20,3,6);
            g.fillRect(27,20,3,6);
        }
        g.dispose();
        return TILES[type]=tile;
    }

    static void drawPiece(Graphics2D g, Piece p, int x, int y, int size, boolean shadow) {
        int[][] shape=p.getShape();
        for (int r=0;r<shape.length;r++) for (int c=0;c<shape[r].length;c++) {
            if (shape[r][c]==0) continue;
            int px=x+size*c, py=y+size*r;
            if (shadow) {
                g.setColor(alpha(color(p.getType()),48));
                g.fillRoundRect(px+1,py+1,size-2,size-2,6,6);
                g.setColor(alpha(color(p.getType()),190));
                g.drawRoundRect(px+1,py+1,size-3,size-3,6,6);
            } else g.drawImage(gem(p.getType()),px,py,size,size,null);
        }
    }

    @Override protected void paintComponent(Graphics source) {
        Graphics2D g=smooth(source);
        g.scale(getWidth()/240.0,getHeight()/480.0);
        g.drawImage(grid,0,0,null);
        double hit=hitAt==0 ? 0 : Math.max(0,1-(System.nanoTime()-hitAt)/350_000_000.0);
        if (hit>0) g.translate(Math.sin(hit*43)*5*hit,Math.cos(hit*32)*3*hit);
        int[][] cells=board.getCells();
        for (int r=0;r<20;r++) for (int col=0;col<10;col++) {
            int type=cells[r][col];
            if (type!=0) g.drawImage(gem(type),col*24,r*24,24,24,null);
        }
        Piece p=board.getCurrentPiece();
        if (p!=null) {
            int landing=board.landingY();
            if (ghost && landing!=board.getPieceY())
                drawPiece(g,p,board.getPieceX()*24,landing*24,24,true);
            drawPiece(g,p,board.getPieceX()*24,board.getPieceY()*24,24,false);
        }
        if (hit>0) {
            g.setColor(alpha(PINK,(int)(74*hit)));
            g.fillRect(-7,-7,255,500);
            g.setColor(alpha(PINK,(int)(245*hit)));
            g.setStroke(new BasicStroke(9));
            g.drawRect(0,0,240,480);
        }
        g.dispose();
    }
}
