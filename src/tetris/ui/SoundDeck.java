package tetris.ui;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import javax.sound.sampled.*;

/** 별도 리소스 없이 합성한 8마디 루프와 짧은 효과음. 소리 장치가 없어도 대전은 계속된다. */
public final class SoundDeck implements AutoCloseable {
    public enum Cue { MOVE, ROTATE, HOLD, LOCK, DROP, CLEAR, CHAIN, FIRE, HIT, COUNT, GO, WIN, LOSE, CHAT }
    public static final int RATE=24000;
    public static final AudioFormat FORMAT=new AudioFormat(RATE,16,1,true,false);
    private static final int STEP=RATE/8;
    private final Queue<Cue> events=new ConcurrentLinkedQueue<>();
    private volatile boolean music=true, sound=true, closed;
    private boolean started;
    private java.util.function.Consumer<Cue> listener;

    public void music(boolean on) { music=on; }
    public void sound(boolean on) { sound=on; }
    public void onCue(java.util.function.Consumer<Cue> listener) { this.listener=listener; }

    public void play(Cue cue) {
        if (closed) return;
        if (listener!=null) listener.accept(cue);
        if (!started) {
            started=true;
            Thread t=new Thread(this::stream,"tetris-audio");
            t.setDaemon(true);
            t.start();
        }
        if (sound && events.size()<32) events.offer(cue);
    }

    // 합성은 EDT 밖에서 한 번만 수행하고 녹화와 실시간 재생에 같은 파형을 사용한다.
    private static class Bank {
        static final float[] LOOP=compose();
        static final EnumMap<Cue,float[]> TONES=new EnumMap<>(Cue.class);
        static { for(Cue cue:Cue.values()) TONES.put(cue,create(cue)); }
    }
    private static double pitch(int note) { return 440*Math.pow(2,(note-69)/12.0); }
    private static void tone(float[] out,int at,double f,double end,double duration,double volume,int kind) {
        int length=(int)(duration*RATE);
        double phase=0;
        for (int i=0;i<length && i+at<out.length;i++) {
            double t=i/(double)length;
            phase+=(f+(end-f)*t)/RATE;
            double sine=Math.sin(2*Math.PI*phase);
            double v=switch(kind) {
                case 1 -> .7*sine+.3*Math.sin(4*Math.PI*phase);
                case 2 -> 1-4*Math.abs(phase-Math.floor(phase)-.5);
                case 3 -> Math.sin(i*42.819+Math.sin(i*7.3)*80);
                default -> sine;
            };
            double envelope=Math.min(1,i/88.0)*(1-t)*(1-t);
            out[at+i]+=(float)(v*volume*envelope);
        }
    }

    private static float[] compose() {
        float[] track=new float[128*STEP];
        int[] bass={42,38,45,40,42,38,45,40};
        int[][] riffs={{73,76,78,81,78,76,73,71},{69,73,76,78,76,73,69,68},
                {69,73,76,80,81,76,73,76},{71,76,80,83,80,76,73,71}};
        for (int i=0;i<128;i++) {
            int bar=i/16, beat=i%16, pos=i*STEP;
            double b=pitch(bass[bar]);
            if (beat%4==0) tone(track,pos,145,38,.17,.23,0);
            if (beat%4==2) tone(track,pos,0,0,.062,.055,3);
            if (beat%8==4) tone(track,pos,0,0,.118,.095,3);
            if (beat%4==0 || beat%8==3) tone(track,pos,b,b,.35,.19,2);
            if (beat%2==0) {
                int note=riffs[bar%4][beat/2];
                double hz=pitch(note);
                tone(track,pos,hz,hz,.25,.054,1);
                tone(track,pos+STEP*3,hz,hz,.26,.017,0);
                if (bar>=4 && beat%8!=6) tone(track,pos,hz*.5,hz*.5,.43,.085,2);
            }
        }
        return track;
    }

    private static float[] create(Cue cue) {
        float[] data=new float[RATE*2];
        int[] notes=switch(cue) {
            case WIN -> new int[]{66,69,73,78,81,85,90};
            case LOSE -> new int[]{69,65,62,57,50};
            case GO -> new int[]{67,74,79};
            case CLEAR -> new int[]{69,73,76,81};
            case CHAIN -> new int[]{73,76,81,85,88};
            case HOLD -> new int[]{74,81};
            case CHAT -> new int[]{83,88};
            default -> new int[0];
        };
        int hop=(cue==Cue.WIN || cue==Cue.LOSE)?STEP:STEP/2;
        for(int i=0;i<notes.length;i++) {
            double hz=pitch(notes[i]);
            tone(data,i*hop,hz,hz,i==notes.length-1?.52:.22,.23,1);
        }
        switch(cue) {
            case COUNT -> tone(data,0,665,665,.13,.19,0);
            case MOVE -> tone(data,0,345,215,.045,.11,2);
            case ROTATE -> tone(data,0,490,810,.09,.14,1);
            case LOCK -> tone(data,0,190,89,.105,.26,2);
            case DROP -> {
                tone(data,0,580,70,.115,.15,2);
                tone(data,1200,130,35,.20,.38,0);
            }
            case FIRE -> tone(data,0,250,1280,.34,.15,1);
            case HIT -> {
                tone(data,0,173,35,.36,.39,2);
                tone(data,0,0,0,.28,.23,3);
            }
            default -> { }
        }
        int last=data.length;
        while (last>0 && data[last-1]==0) last--;
        return Arrays.copyOf(data,last);
    }
    public static void mixMusic(float[] buffer,int start) {
        float[] loop=Bank.LOOP;
        for(int i=0;i<buffer.length;i++) buffer[i]+=loop[(start+i)%loop.length];
    }
    public static void mixCue(float[] buffer,int at,Cue cue) {
        float[] effect=Bank.TONES.get(cue);
        for(int i=0;i<effect.length && i+at<buffer.length;i++) buffer[i+at]+=effect[i];
    }
    public static void pcm(float[] data,byte[] bytes) {
        for(int i=0;i<data.length;i++) {
            int s=(int)(Math.max(-1,Math.min(1,data[i]))*30000);
            bytes[i*2]=(byte)s;
            bytes[i*2+1]=(byte)(s>>8);
        }
    }
    private void stream() {
        try (SourceDataLine line=AudioSystem.getSourceDataLine(FORMAT)) {
            line.open(FORMAT,4096);
            line.start();
            int cursor=0;
            float[] block=new float[512], tail=new float[RATE*2];
            byte[] bytes=new byte[block.length*2];
            while (!closed) {
                Cue cue;
                while ((cue=events.poll())!=null) mixCue(tail,0,cue);
                System.arraycopy(tail,0,block,0,block.length);
                System.arraycopy(tail,block.length,tail,0,tail.length-block.length);
                Arrays.fill(tail,tail.length-block.length,tail.length,0);
                if (!sound) Arrays.fill(block,0);
                if (music) mixMusic(block,cursor);
                cursor=(cursor+block.length)%Bank.LOOP.length;
                pcm(block,bytes);
                line.write(bytes,0,bytes.length);
            }
            line.stop();
            line.flush();
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            System.out.println("오디오 장치 사용 불가 · 무음으로 진행합니다.");
        }
    }
    @Override public void close() { closed=true; }
}
