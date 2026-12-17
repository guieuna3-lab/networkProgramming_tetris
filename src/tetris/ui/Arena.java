package tetris.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Random;
import javax.swing.*;
import tetris.game.*;
import static tetris.ui.Art.*;

/** 논리 좌표에서만 그린다. 창 크기와 무관하게 보드와 이펙트의 위치가 일치한다. */
final class Arena extends JPanel {
    static final int W=840,H=554,LEFT=80,RIGHT=520,TOP=54;
    private static final BufferedImage SKY=sky(W,H);
    private static final String[] CLEAR={"","SINGLE","DOUBLE","TRIPLE","QUAD"};
    private final BoardView mine, rival;
    private final Board board;
    private final PieceQueue pieces;
    private final JLabel score, enemyScore, next;
    private final ArrayList<Effect> effects=new ArrayList<>();
    private record Effect(long time, int life, Painter paint) { }
    private interface Painter { void draw(Graphics2D g, double t); }
    private final Random rng=new Random();
    private final long epoch=System.nanoTime();
    private String player="PLAYER", opponent="대기 중", banner="READY";
    private Color bannerColor=CYAN;
    private long bannerTime;
    private int round, combo, lines;
    private boolean ghost=true;

    Arena(BoardView mine, BoardView rival, Board board, PieceQueue pieces,
          JLabel score, JLabel enemyScore, JLabel next) {
        this.mine=mine; this.rival=rival; this.board=board; this.pieces=pieces;
        this.score=score; this.enemyScore=enemyScore; this.next=next;
        setLayout(null);
        setBackground(NIGHT);
        setPreferredSize(new Dimension(W,H));
        add(mine); add(rival);
    }
    private double scale() { return Math.min(getWidth()/(double)W,getHeight()/(double)H); }
    @Override public void doLayout() {
        double s=scale();
        int w=(int)Math.round(240*s), h=(int)Math.round(480*s);
        int y=(int)Math.round((getHeight()-H*s)/2+TOP*s);
        mine.setBounds((int)Math.round((getWidth()-W*s)/2+LEFT*s),y,w,h);
        rival.setBounds((int)Math.round((getWidth()-W*s)/2+RIGHT*s),y,w,h);
    }
    private Graphics2D stage(Graphics src) {
        Graphics2D g=smooth(src);
        double s=scale();
        g.translate((getWidth()-W*s)/2,(getHeight()-H*s)/2);
        g.scale(s,s);
        return g;
    }
    void waiting(String name) {
        player = name;
        opponent = "대기 중";
        effects.clear();
        mine.resetEffects();
        rival.resetEffects();
        banner("WAITING", DIM);
    }
    void round(String name, String other) {
        player=name; opponent=other; round++;
        lines=combo=0;
        effects.clear();
        mine.resetEffects(); rival.resetEffects();
        mine.ghost(ghost);
        banner=null;
    }
    void toggleGhost() { ghost=!ghost; mine.ghost(ghost); }
    void banner(String text, Color color) {
        banner=text;
        bannerTime=System.nanoTime();
        bannerColor=color;
        if (text!=null && !text.equals("GO!")) {
            effects.clear();
            mine.ghost(false);
            if (text.equals("WIN")) burst(420,235,70,GOLD,180);
        }
    }
    void countdown(int n) {
        banner=Integer.toString(n);
        bannerColor=ICE;
        bannerTime=System.nanoTime();
    }
    private void effect(int ms, Painter painter) {
        effects.add(new Effect(System.nanoTime(),ms,painter));
        if (effects.size()>64) effects.remove(0);
    }
    private void burst(int x, int y, int count, Color tint, int speed) {
        double[] angle=rng.doubles(count,0,Math.PI*2).toArray();
        double[] radius=rng.doubles(count,speed*.18,speed).toArray();
        effect(740,(g,t)->{
            for (int i=0;i<count;i++) {
                double d=radius[i]*(1-Math.pow(1-t,3));
                int px=x+(int)(d*Math.cos(angle[i]));
                int py=y+(int)(d*Math.sin(angle[i])+85*t*t);
                spark(g,px,py,(int)((3+i%6)*(1-t))+1,alpha(i%3==0?ICE:tint,(int)(250*(1-t))));
            }
        });
    }
    void hold() {
        effect(360,(g,t)->glow(g,420,105,(float)(25+52*t),alpha(GOLD,(int)(130*(1-t)))));
    }
    void lock(Piece piece, int x, int start, int bottom, int cleared, int rows, boolean hard, int received) {
        Color tint=BoardView.color(piece.getType());
        int px=LEFT+x*24,py=TOP+bottom*24,width=piece.getShape()[0].length*24;
        int floor=py+piece.getShape().length*24;
        if (hard && bottom>start) {
            effect(235,(g,t)->{
                int top=(int)(TOP+24*start+(floor-TOP-24*start)*t);
                g.setPaint(new GradientPaint(px,top,alpha(tint,0),px,floor,alpha(tint,(int)(175*(1-t)))));
                g.fillRect(px,top,width,floor-top);
                g.setColor(alpha(ICE,(int)(180*(1-t))));
                for (int i=0;i<=width;i+=24) g.drawLine(px+i,top,px+i,floor);
            });
        }
        effect(180,(g,t)->{
            g.setColor(alpha(ICE,(int)(215*(1-t))));
            int[][] shape=piece.getShape();
            for (int r=0;r<shape.length;r++) for (int c=0;c<shape[r].length;c++)
                if (shape[r][c]!=0) g.fillRoundRect(px+24*c,py+24*r,24,24,6,6);
        });
        burst(px+width/2,floor-4,9,tint,44);
        if (received>0) mine.impact();
        combo=cleared>0 ? combo+1 : 0;
        lines+=cleared;
        if (cleared==0) return;
        for (int r=0;r<20;r++) if ((rows & 1<<r)!=0) {
            int y=TOP+24*r+12;
            burst(LEFT+120,y,23,tint,143);
            effect(325,(g,t)->{
                int half=(int)(12*(1-t))+1;
                g.setColor(alpha(ICE,(int)(250*(1-t))));
                g.fillRect(LEFT,y-half,240,2*half);
                glow(g,LEFT+240*t,y,45,alpha(CYAN,(int)(215*(1-t))));
            });
        }
        String text=CLEAR[Math.min(4,cleared)];
        int chain=combo;
        effect(910,(g,t)->{
            int y=TOP+215-(int)(42*t);
            int a=(int)(255*Math.min(1,(1-t)*3));
            Font f=display((int)(31+8*Math.sin(Math.min(1,t*4)*Math.PI)));
            center(g,text,LEFT+122,y+3,f,alpha(NIGHT,a));
            center(g,text,LEFT+120,y,f,alpha(GOLD,a));
            if (chain>1) center(g,"COMBO ×"+chain,LEFT+120,y+27,display(19),alpha(ICE,a));
        });
    }
    void attack(boolean incoming,int amount) {
        int start=(incoming?RIGHT:LEFT)+120, end=(incoming?LEFT:RIGHT)+120;
        Color c=incoming?PINK:CYAN;
        effect(620,(g,t)->{
            for (int k=12;k>=0;k--) {
                double u=t-k*.015;
                if (u<0) continue;
                int x=(int)(start+(end-start)*u),y=(int)(394-212*Math.sin(Math.PI*u)-52*u);
                int r=16-k;
                g.setColor(alpha(c,190-14*k));
                g.fillOval(x-r,y-r,2*r,2*r);
                if (k==0) {
                    glow(g,x,y,52,c);
                    g.setColor(ICE);
                    g.fillOval(x-12,y-12,24,24);
                    center(g,"+"+amount,x,y+5,display(12),NIGHT);
                }
            }
        });
    }
    void impact(boolean incoming) {
        (incoming?mine:rival).impact();
        burst((incoming?LEFT:RIGHT)+120,342,30,incoming?PINK:CYAN,93);
    }
    void tick() {
        long now=System.nanoTime();
        effects.removeIf(e->now-e.time()>=e.life()*1_000_000L);
        if ("GO!".equals(banner) && now-bannerTime>530_000_000L) banner=null;
        repaint();
    }

    @Override protected void paintComponent(Graphics src) {
        super.paintComponent(src);
        Graphics2D g=stage(src);
        g.drawImage(SKY,0,0,null);
        double sec=(System.nanoTime()-epoch)/1e9;
        for (int i=0;i<38;i++) {
            int x=(i*173+37)%W, y=(int)((i*79+sec*(9+i%9))%H);
            spark(g,x,y,2+i%4,alpha(ICE,(int)(115+90*Math.sin(sec*2.7+i))));
        }
        for (int i=0;i<3;i++) {
            double t=(sec*.17+i*.34)%1;
            int x=(int)(W*(1.5-2*t)),y=(int)(H*t);
            g.setPaint(new GradientPaint(x,y,alpha(ICE,160),x+94,y-36,alpha(CYAN,0)));
            g.drawLine(x,y,x+94,y-36);
        }
        boardFrame(g,LEFT,CYAN,"YOU",player,score.getText());
        boardFrame(g,RIGHT,PINK,"RIVAL",opponent,enemyScore.getText());
        center(g,round==0?"STANDBY":"ROUND  "+String.format("%02d",round),420,33,display(14),ICE);
        preview(g,58,"HOLD",pieces.held(),pieces.available()?GOLD:DIM);
        preview(g,160,next.getText(),next.getText().endsWith("-") ? null : pieces.peek(),CYAN);
        glow(g,420,306,74,alpha(new Color(0x9755FF),118));
        g.setStroke(new BasicStroke(2));
        g.setColor(alpha(CYAN,168));g.drawArc(376,261,88,88,(int)(sec*45),146);
        g.setColor(alpha(PINK,190));g.drawArc(376,261,88,88,(int)(sec*45)+180,146);
        center(g,"VS",419,322,display(40),new Color(0x632BBD));
        center(g,"VS",417,318,display(40),ICE);
        center(g,"LINES   "+lines,420,383,display(14),ICE);
        center(g,"COMBO   "+combo,420,410,display(14),combo>1?GOLD:DIM);
        int pending=board.getPendingGarbage();
        center(g,pending>0?"INCOMING  +"+pending:"INCOMING",420,463,display(12),pending>0?PINK:DIM);
        for(int i=0;i<10;i++) {
            g.setColor(i<pending ? PINK : new Color(0x354673));
            g.fillRoundRect(356+i*13,475,10,17,4,4);
        }
        if (pending>0) glow(g,420,481,64,alpha(PINK,(int)(55+35*Math.sin(sec*8))));
        if (board.getCells()[3][4]!=0 || board.getCells()[3][5]!=0)
            center(g,"DANGER",420,526,display(15),alpha(PINK,(int)(170+80*Math.sin(sec*9))));
        g.dispose();
    }

    private void boardFrame(Graphics2D g, int x, Color color, String tag, String name, String scoreText) {
        for (int i=6;i>=0;i--) {
            g.setColor(alpha(color,i==0?235:13));
            g.setStroke(new BasicStroke(i*2+2));
            g.drawRoundRect(x-4,TOP-4,248,488,10,10);
        }
        g.setColor(color);
        g.fillRoundRect(x-4,12,58,26,9,9);
        center(g,tag,x+24,30,display(12),NIGHT);
        g.setColor(ICE);
        g.setFont(font(15));
        Shape old=g.getClip();
        g.clipRect(x+61,8,95,34);
        g.drawString(name,x+62,31);
        g.setClip(old);
        String value=scoreText.substring(scoreText.lastIndexOf(' ')+1);
        g.setFont(display(value.length()>6?13:19));
        g.setColor(color);
        g.drawString(value,x+242-g.getFontMetrics().stringWidth(value),32);
        g.setStroke(new BasicStroke(1));
        for (int i=0;i<3;i++) {
            int a=x==LEFT?x-23:x+252;
            g.fillPolygon(new int[]{a,a+8,a+8,a},new int[]{66+13*i,61+13*i,70+13*i,75+13*i},4);
        }
    }
    private void preview(Graphics2D g,int y,String title,Piece p,Color accent) {
        g.setColor(alpha(NIGHT,205));g.fillRoundRect(355,y,130,88,19,19);
        g.setColor(alpha(accent,126));g.drawRoundRect(355,y,130,88,19,19);
        center(g,title,420,y+22,display(13),accent);
        if (p!=null) {
            int[][] shape=p.getShape();
            BoardView.drawPiece(g,p,420-10*shape[0].length,y+54-10*shape.length,20,false);
        } else center(g,title.equals("HOLD")?"C":"-",420,y+62,display(19),DIM);
    }

    @Override protected void paintChildren(Graphics src) {
        super.paintChildren(src);
        Graphics2D g=stage(src);
        long now=System.nanoTime();
        if (banner!=null) {
            double elapsed=(now-bannerTime)/1e9;
            boolean go=banner.equals("GO!");
            boolean result=banner.equals("WIN") || banner.equals("LOSE");
            if (!go) {
                g.setColor(alpha(NIGHT,result?150:107));
                g.fillRect(0,0,W,H);
            }
            int size=(int)((banner.length()>6?43:78)+18*Math.exp(-elapsed*10)*Math.sin(elapsed*19));
            int y=304;
            glow(g,420,270,175,alpha(bannerColor,85));
            if (result) {
                g.setColor(alpha(NIGHT,218));
                g.fillPolygon(new int[]{166,707,674,133},new int[]{210,210,345,345},4);
                g.setColor(bannerColor);
                g.fillRect(166,209,541,3);g.fillRect(133,343,541,3);
            }
            center(g,banner,425,y+6,display(size),NIGHT);
            center(g,banner,420,y,display(size),bannerColor);
        }
        for (Effect e:effects) {
            double t=(now-e.time())/(e.life()*1e6);
            if (t>=0 && t<1) e.paint().draw(g,t);
        }
        g.dispose();
    }
}
