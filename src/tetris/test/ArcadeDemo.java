package tetris.test;

import java.awt.*;
import java.awt.image.*;
import java.io.*;
import java.net.ServerSocket;
import java.nio.*;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import javax.sound.sampled.*;
import javax.swing.*;
import tetris.game.*;
import tetris.ui.*;
import static tetris.test.BoardSyncGuiTest.*;
import static tetris.test.MatchGuiTest.*;
import static tetris.test.ArcadeGuiTest.*;
import static tetris.test.AttackGuiTest.action;

/** 선택 실행하는 시연 녹화. 화면 전체나 마이크에 접근하지 않고 두 Swing 패널만 사용한다. */
public final class ArcadeDemo {
    private static final int W = 1760, H = 990, FPS = 24;
    private static final Color CYAN = new Color(0x55F1FF), PINK = new Color(0xFF789E);
    private final BufferedImage canvas = new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
    private final int[] pixels = ((DataBufferInt)canvas.getRaster().getDataBuffer()).getData();
    private final byte[][] buffers = new byte[2][W*H*4];
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private Future<?> previous;
    private int lastChapter;
    private long drawTime, writeTime;
    private record Note(long time, SoundDeck.Cue cue) { }
    private final ArrayList<Note> notes = new ArrayList<>();
    private ArcadeMain left, right;
    private GameFrame a, b;
    private long start;
    private int frames, samples, chapter;
    private String title, description;
    private OutputStream pipe;
    private Path folder;

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("ArcadeDemo <ffmpeg> <output-directory>");
        // 녹화 루프가 두 창을 직접 그리므로 EDT에 같은 장면의 재그리기를 쌓지 않는다.
        RepaintManager previous = RepaintManager.currentManager((JComponent)null);
        try {
            RepaintManager.setCurrentManager(new RepaintManager() {
                @Override public void addDirtyRegion(JComponent c,int x,int y,int w,int h) { }
            });
            new ArcadeDemo().record(args[0], Path.of(args[1]));
        } finally {
            RepaintManager.setCurrentManager(previous);
        }
    }

    private void record(String ffmpeg,Path target) throws Exception {
        folder = Files.createDirectories(target);
        Path temp = Files.createTempDirectory(Files.createDirectories(Path.of("bin")),"arcade-");
        String video = temp.resolve("game.mp4").toString();
        String wave = temp.resolve("music.wav").toString();
        Process encoder = new ProcessBuilder(ffmpeg,"-loglevel","error","-f","rawvideo","-pix_fmt","bgr0",
                "-s",W+"x"+H,"-r",""+FPS,"-i","-","-c:v","libx264","-preset","superfast","-threads","4","-crf","15",
                "-pix_fmt","yuv420p",video).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try (OutputStream stream = encoder.getOutputStream()) {
            pipe = stream;
            perform();
            if (previous != null) previous.get();
        } finally {
            writer.shutdownNow();
            edt(() -> { close(right); close(left); });
            check(encoder.waitFor() == 0,"encoding");
        }
        System.out.printf("Average render %.1f ms, pipe %.1f ms%n",drawTime/1e6/samples,writeTime/1e6/frames);
        writeAudio(wave);
        int code = new ProcessBuilder(ffmpeg,"-loglevel","error","-y","-i",video,"-i",wave,
                "-c:v","copy","-c:a","aac","-b:a","128k","-movflags","+faststart",
                folder.resolve("OrbitDrop-demo.mp4").toString()).inheritIO().start().waitFor();
        check(code == 0,"audio mix");
        System.out.printf("PASS %d frames, %d captures, %d audio cues, %.2f seconds%n",
                frames,samples,notes.size(),frames/(double)FPS);
    }

    private void writeAudio(String file) throws Exception {
        float[] track = new float[frames*SoundDeck.RATE/FPS];
        int first = sample(notes.get(0));
        float[] loop = new float[track.length-first];
        SoundDeck.mixMusic(loop,0);
        System.arraycopy(loop,0,track,first,loop.length);
        for (Note note : notes) SoundDeck.mixCue(track,sample(note),note.cue());
        for (int i=0; i<SoundDeck.RATE; i++) track[track.length-1-i] *= i/(float)SoundDeck.RATE;
        byte[] pcm = new byte[track.length*2];
        SoundDeck.pcm(track,pcm);
        try (AudioInputStream in = new AudioInputStream(new ByteArrayInputStream(pcm),SoundDeck.FORMAT,track.length)) {
            AudioSystem.write(in, AudioFileFormat.Type.WAVE, new File(file));
        }
    }

    private int sample(Note note) {
        return (int)((note.time()-start)*SoundDeck.RATE/1_000_000_000L);
    }

    private void section(String name,String text) {
        chapter++;
        title = name;
        description = text;
        System.out.printf("%5.2f   %s%n",frames/(double)FPS,title);
    }

    private void drawWindow(Graphics2D g,ArcadeMain menu,int x,Color color) {
        JFrame window = game(menu) == null ? menu : game(menu);
        Container pane = window.getContentPane();
        int w = pane.getWidth(), h = pane.getHeight();
        int y = 485-h/2;
        int pos = x-w/2;
        g.setColor(color);
        g.setStroke(new BasicStroke(3));
        g.drawRoundRect(pos-2,y-2,w+4,h+4,8,8);
        Graphics2D surface = (Graphics2D) g.create(pos,y,w,h);
        surface.setStroke(new BasicStroke(1));
        pane.printAll(surface);
        surface.dispose();
    }

    private void capture() {
        Graphics2D g = canvas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if (lastChapter != chapter) {
            lastChapter = chapter;
            backdrop(g);
        }
        drawWindow(g,left,450,CYAN);
        drawWindow(g,right,1310,PINK);
        g.dispose();
    }

    private void backdrop(Graphics2D g) {
        g.setPaint(new GradientPaint(0,0,new Color(0x071B3A),W,H,new Color(0x241338)));
        g.fillRect(0,0,W,H);
        g.setColor(new Color(0x3F4666));
        for (int i=0;i<190;i++) g.fillOval((i*319)%W,(i*113)%H,2,2);
        g.setFont(new Font("Arial Black",Font.BOLD|Font.ITALIC,42));
        g.setColor(CYAN);
        g.drawString("ORBIT DROP",35,77);
        g.setFont(new Font("Malgun Gothic",Font.BOLD,24));
        g.setColor(new Color(0xBABFDF));
        String caption = "네트워크 프로그래밍    /    로컬 TCP 자동 시연";
        g.drawString(caption,W-38-g.getFontMetrics().stringWidth(caption),70);
        for (int i=0;i<9;i++) {
            g.setColor(i+1==chapter ? Color.WHITE : i<chapter ? CYAN : new Color(0x394368));
            g.fillRoundRect(645+53*i,57,45,7,7,7);
        }
        g.setColor(CYAN);
        g.setFont(new Font("Arial Black",Font.BOLD|Font.ITALIC,36));
        g.drawString("0"+chapter,40,932);
        g.setColor(Color.WHITE);
        g.setFont(new Font("Malgun Gothic",Font.BOLD,34));
        g.drawString(title,125,930);
        int line = 165+g.getFontMetrics().stringWidth(title);
        g.setColor(new Color(0x505877));
        g.fillRect(line,902,2,34);
        g.setFont(new Font("Malgun Gothic",Font.BOLD,27));
        g.setColor(new Color(0xD3E1FC));
        g.drawString(description,line+40,928);
    }

    // 바쁜 프레임은 복제하여 벽시계, 게임 타이머, 녹화 음원을 동기화한다.
    private void show(int ms) throws Exception {
        long end = System.nanoTime()+ms*1_000_000L;
        do {
            long due = start+frames*1_000_000_000L/FPS-System.nanoTime()
                    - Math.min(30_000_000,drawTime/Math.max(1,samples));
            if (due>0) Thread.sleep(due/1_000_000,(int)(due%1_000_000));
            long now = System.nanoTime();
            edt(this::capture);
            byte[] raw = buffers[samples++ % buffers.length];
            ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(pixels);
            drawTime += System.nanoTime()-now;
            if (previous != null) previous.get();
            int wanted = 1+(int)((System.nanoTime()-start)*FPS/1_000_000_000L);
            int count = Math.max(1,wanted-frames);
            frames += count;
            previous = writer.submit(() -> {
                long before = System.nanoTime();
                for (int i=0; i<count; i++) pipe.write(raw);
                writeTime += System.nanoTime()-before;
                return null;
            });
        } while (System.nanoTime()<end);
    }

    private ArcadeMain open(String name, int port) {
        ArcadeMain menu = new ArcadeMain();
        menu.setVisible(true);
        set(menu,"player",name);
        set(menu,"port",Integer.toString(port));
        return menu;
    }

    private void keys(GameFrame player, String... keys) throws Exception {
        edt(() -> { for (String key : keys) action(player,key); });
    }

    private void say(GameFrame player,String text) throws Exception {
        edt(() -> { input(player).setText(text); input(player).postActionEvent(); });
    }

    private void stack(GameFrame player) throws Exception {
        boolean[] active = {true};
        for (int i=0; i<22 && active[0]; i++) {
            edt(() -> {
                active[0] = playing(player);
                if (active[0]) action(player,"hardDrop");
            });
            show(210);
        }
        await(() -> rematch(a).isEnabled() && rematch(b).isEnabled());
    }

    // 점수와 패킷은 변경하지 않는다. 고정 직전의 예시 배치와 연습용 블록만 준비한다.
    private void pile(GameFrame f,String... rows) {
        Board board = mine(f);
        board.reset();
        for (int r=0;r<rows.length;r++) {
            for (int c=0;c<10;c++) board.getCells()[20-rows.length+r][c] = rows[r].charAt(c)-'0';
        }
        check(board.spawn(new Piece(2)), "fixture");
        while (board.move(-1,0)) { }
        action(f,"hardDrop");
    }

    private void perform() throws Exception {
        int port;
        try (ServerSocket reservation = new ServerSocket(0)) { port = reservation.getLocalPort(); }
        edt(() -> { left = open("현빈",port); right = open("수민",port); });
        section("방 만들기", "왼쪽에서 서버를 열고 오른쪽에서 같은 포트로 참가합니다.");
        edt(this::capture);
        start = System.nanoTime();
        show(1800);
        edt(() -> click(left,"host"));
        await(() -> game(left)!=null && input(game(left)).isEnabled());
        edt(() -> {
            a = game(left);
            ((SoundDeck) field(a,"audio")).onCue(c -> notes.add(new Note(System.nanoTime(),c)));
        });
        show(1500);
        section("대전 시작", "두 번째 플레이어가 입장하면 두 화면의 카운트다운이 시작됩니다.");
        edt(() -> click(right,"join"));
        show(2900);
        await(() -> game(right)!=null && playing(a) && playing(game(right)));
        edt(() -> b = game(right));

        section("블록 보관과 착지", "C로 블록을 보관하고 테두리로 착지 위치를 확인합니다. Space를 누르면 즉시 고정됩니다.");
        keys(a,"hold");
        show(750);
        keys(a,"rotate","moveLeft","moveLeft");
        keys(b,"moveRight","moveRight");
        show(710);
        keys(a,"hardDrop");
        show(650);
        keys(b,"hardDrop");
        show(650);
        keys(a,"moveRight","moveRight","hardDrop");
        keys(b,"moveLeft","moveLeft","hardDrop");
        show(900);
        edt(() -> check(mine(a).encode().equals(other(b).encode()) && mine(b).encode().equals(other(a).encode()),
                "synchronized boards"));

        section("연속 공격", "테스트 판에서 두 줄씩 연속으로 지웁니다. 상대의 INCOMING에 방해 줄이 쌓입니다.");
        edt(() -> {
            pile(a,"0000000070","6000007770","6610000440","6110004466","2255003366",
                    "2245007333","1144007666","3334007226","5355001122");
            pile(b,"0000000006","4000000076","4400000776","1455000533","1220005333",
                    "1221055224","6661077444","1161077633","3555044633");
            check(mine(a).spawn(new Piece(2)), "double");
            check(mine(b).spawn(new Piece(1)) && mine(b).rotate() && mine(b).move(1,0), "quad");
            timer(a).restart();
            timer(b).restart();
        });
        show(1100);
        keys(a,"hardDrop");
        show(1050);
        edt(() -> {
            check(mine(a).getScore()==300 && mine(b).getPendingGarbage()==1, "first attack");
            check(mine(a).spawn(new Piece(2)), "second double");
        });
        show(860);
        keys(a,"hardDrop");
        show(235);
        BufferedImage combo = snapshot();
        show(980);
        edt(() -> check(mine(a).getScore()==600 && mine(b).getPendingGarbage()==2,"combo"));

        section("네 줄 반격", "수민이 네 줄을 지워 800점을 얻습니다. 현빈이 다음 블록을 고정하면 방해 줄 네 개가 올라옵니다.");
        show(530);
        keys(b,"hardDrop");
        show(1250);
        edt(() -> check(mine(b).getScore()==800 && mine(a).getPendingGarbage()==4,"quad attack"));
        keys(a,"moveRight","moveRight","hardDrop");
        show(1130);
        edt(() -> check(mine(a).getPendingGarbage()==0 && mine(a).encode().chars().filter(c -> c=='8').count()==36,
                "deferred garbage"));

        section("실시간 채팅", "같은 방에만 메시지를 보냅니다. Enter로 전송하면 바로 블록을 움직일 수 있습니다.");
        say(b,"네 줄 반격! ^^");
        show(1000);
        say(a,"이번 판은 아직 몰라!");
        show(930);
        keys(a,"moveLeft","moveLeft","hardDrop");
        show(880);
        edt(() -> check(chat(a).contains("수민: 네 줄 반격!") && chat(b).contains("현빈: 이번 판"),"chat"));
        BufferedImage chatShot = snapshot();

        section("승패 판정", "블록이 쌓여 다음 블록을 놓을 수 없으면 서버가 두 플레이어에게 결과를 보냅니다.");
        stack(b);
        edt(() -> check(status(a).contains("승리") && status(b).contains("패배"),"first result"));
        say(b,"GG");
        show(1820);
        section("재대결", "두 사람이 동의하면 점수와 판이 초기화되고 전적은 유지됩니다.");
        edt(() -> rematch(a).doClick(0));
        show(1450);
        edt(() -> rematch(b).doClick(0));
        show(3100);
        edt(() -> check(playing(a) && playing(b) && mine(a).getScore()==0 && mine(b).getScore()==0,
                "round reset"));
        section("두 번째 경기", "이번에는 현빈이 중앙에 블록을 쌓습니다. 두 플레이어 모두 1승 1패로 경기를 마칩니다.");
        keys(b,"rotate","moveRight","hardDrop");
        show(500);
        stack(a);
        edt(() -> {
            check(status(b).contains("승리") && status(a).contains("패배"),"second result");
            for (GameFrame f : new GameFrame[]{a,b})
                check(label(f,"recordLabel").getText().equals("1승 1패"),"session record");
        });
        say(a,"GG!");
        show(2250);
        edt(() -> ((SoundDeck) field(a,"audio")).onCue(null));
        ImageIO.write(combo,"png",folder.resolve("combo.png").toFile());
        ImageIO.write(chatShot,"png",folder.resolve("chat.png").toFile());
    }

    private BufferedImage snapshot() {
        BufferedImage copy = new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
        copy.setData(canvas.getRaster());
        return copy;
    }
}
