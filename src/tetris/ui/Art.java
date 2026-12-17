package tetris.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.Random;
import javax.swing.*;

final class Art {
    static final Color CYAN = new Color(0x55F1FF), PINK = new Color(0xFF6788),
            GOLD = new Color(0xFFDF72), ICE = new Color(0xECF8FF), DIM = new Color(0xA5B7DD),
            NIGHT = new Color(0x080F29), PANEL = new Color(0x101B3A);
    static final String UI = "Malgun Gothic";
    private Art() { }

    static Color alpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.min(255, Math.max(0, a)));
    }
    static Graphics2D smooth(Graphics source) {
        Graphics2D g = (Graphics2D) source.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        return g;
    }
    static Font font(int size) { return new Font(UI, Font.BOLD, size); }
    static Font display(int size) { return new Font("Arial Black", Font.BOLD | Font.ITALIC, size); }
    static void center(Graphics2D g, String value, int x, int y, Font f, Color color) {
        g.setFont(f);
        g.setColor(color);
        g.drawString(value, x - g.getFontMetrics().stringWidth(value) / 2, y);
    }
    static void glow(Graphics2D g, double x, double y, float radius, Color color) {
        g.setPaint(new RadialGradientPaint((float)x, (float)y, radius,
                new float[]{0, 1}, new Color[]{color, alpha(color, 0)}));
        g.fill(new Ellipse2D.Double(x-radius, y-radius, radius*2, radius*2));
    }
    static void spark(Graphics2D g, int x, int y, int r, Color color) {
        g.setColor(color);
        int d = Math.max(1, r / 4);
        g.fillPolygon(new int[]{x,x+d,x+r,x+d,x,x-d,x-r,x-d},
                new int[]{y-r,y-d,y,y+d,y+r,y+d,y,y-d}, 8);
    }
    static void orbit(Graphics2D source, int x, int y, int radius, Color light, Color shade) {
        Graphics2D g = (Graphics2D) source.create();
        g.translate(x,y);
        g.rotate(-.36);
        int r = radius;
        glow(g, 0, 0, r * 1.65f, alpha(light, 75));
        g.setColor(alpha(light, 175));
        g.setStroke(new BasicStroke(Math.max(1, r*.067f)));
        g.drawArc(-2*r,-r/3,4*r,2*r/3,0,180);
        Shape disc = new Ellipse2D.Double(-r,-r,2*r,2*r);
        g.setPaint(new RadialGradientPaint(-r*.4f,-r*.58f,1.6f*r,
                new float[]{0,.5f,1},new Color[]{light,shade,new Color(0x100F38)}));
        g.fill(disc);
        Shape old = g.getClip();
        g.clip(disc);
        g.setColor(new Color(255,255,255,38));
        g.fillRect(-r,-r/2,2*r,r/7);
        g.fillRect(-r,r/6,2*r,r/4);
        g.setClip(old);
        g.setColor(alpha(light, 230));
        g.drawArc(-2*r,-r/3,4*r,2*r/3,180,180);
        g.setStroke(new BasicStroke(1));
        g.drawArc(-2*r-5,-r/3-4,4*r+10,2*r/3+8,180,173);
        g.dispose();
    }

    // 별과 지평선은 한 번만 그려 두고 움직이는 효과만 매 프레임 갱신한다.
    static BufferedImage sky(int w, int h) {
        BufferedImage sky = new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sky.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new GradientPaint(0,0,new Color(0x050D28),0,h,new Color(0x251254)));
        g.fillRect(0,0,w,h);
        glow(g, 0, h*.54, h*.8f, new Color(10,100,217,128));
        glow(g, w, h*.65, h*.82f, new Color(164,43,164,128));
        glow(g, w*.49, 0, h*.55f, new Color(52,55,162,96));
        Random rng = new Random(93);
        for (int i=0;i<w*h/850;i++) {
            int x=rng.nextInt(w),y=rng.nextInt(h);
            Color c=new Color(200,226,255,rng.nextInt(155)+35);
            if (i%22==0) spark(g,x,y,3+rng.nextInt(4),c);
            else { g.setColor(c); g.fillRect(x,y,1+i%2,1+i%2); }
        }
        orbit(g, w-17, h/4, 44, new Color(0xFF9CD3), new Color(0x9544AF));
        orbit(g, 16, h*7/10, 29, CYAN, new Color(0x1868DA));
        int horizon = h-90;
        g.setPaint(new GradientPaint(0,horizon,new Color(67,115,211,55),0,h,new Color(7,14,44)));
        g.fillRect(0,horizon,w,90);
        g.setColor(new Color(134,125,253,82));
        for (int i=-22;i<=22;i++) g.drawLine(w/2+i*28,horizon,w/2+i*95,h);
        for (int y=0;y<90;y+=4+y/3) g.drawLine(0,horizon+y,w,horizon+y);
        g.dispose();
        return sky;
    }

    static void button(AbstractButton b, Color accent) {
        b.setFocusable(false);
        b.setFont(font(12));
        b.setBackground(PANEL);
        b.setForeground(ICE);
        b.setContentAreaFilled(false);
        b.setOpaque(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(BorderFactory.createEmptyBorder(7,12,7,12));
        b.setUI(new javax.swing.plaf.basic.BasicButtonUI() {
            @Override public void paint(Graphics source, JComponent c) {
                Graphics2D g = smooth(source);
                int w=c.getWidth(), h=c.getHeight();
                boolean lit=b.isEnabled() && (b.getModel().isRollover() || b.isSelected());
                g.setColor(b.isEnabled() ? (lit ? alpha(accent,65) : new Color(0x192748)) : NIGHT);
                g.fillRoundRect(0,0,w-1,h-1,12,12);
                g.setColor(alpha(accent,b.isEnabled() ? (lit?230:135) : 44));
                g.drawRoundRect(0,0,w-1,h-1,12,12);
                center(g,b.getText(),w/2,h/2+4+(b.getModel().isPressed()?1:0),
                        b.getFont(),b.isEnabled() ? (lit?Color.WHITE:accent) : new Color(0x687A9F));
                g.dispose();
            }
        });
        b.setRolloverEnabled(true);
    }
}
