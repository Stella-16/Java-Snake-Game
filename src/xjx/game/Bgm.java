package xjx.game;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.io.File;

/**
 * 背景音乐：循环播放 music 目录下的 wav 文件（直接用现成音频，不做加工）。
 * 开始界面用 menu.wav，游戏内用 bgm_stardew.wav（星露谷啤酒花小曲）。
 * 守护线程播放，支持静音开关，切换场景时调用 stopBgm() 结束。
 */
public class Bgm extends Thread {
    private final String path;//音频文件路径
    private volatile boolean running = true;//线程是否继续
    private volatile boolean muted = false;//是否静音
    private SourceDataLine line;//当前输出线路

    /** @param path 音频文件路径，如 "music//bgm_game.wav" */
    public Bgm(String path) {
        this.path = path;
        setDaemon(true);
        setName("bgm-" + path);
    }

    @Override
    public void run() {
        byte[] buffer = new byte[4096];
        byte[] silence = new byte[4096];
        while (running) {//放完一遍就从头再来，形成循环
            try (AudioInputStream in = AudioSystem.getAudioInputStream(new File(path))) {
                AudioFormat fmt = in.getFormat();
                line = AudioSystem.getSourceDataLine(fmt);
                line.open(fmt);
                line.start();

                int n;
                while (running && (n = in.read(buffer, 0, buffer.length)) > 0) {
                    //静音时写入等长空白数据，保证节奏不变
                    line.write(muted ? silence : buffer, 0, n);
                }

                line.drain();
                line.stop();
                line.close();
                line = null;
            } catch (Exception e) {
                return;//文件缺失或没有音频设备时静默退出，不影响游戏
            }
        }
    }

    /** 切换静音 */
    public void toggleMute() {
        muted = !muted;
    }

    /** 当前是否静音 */
    public boolean isMuted() {
        return muted;
    }

    /** 停止播放 */
    public void stopBgm() {
        running = false;
        if (line != null) {
            line.close();//关闭音频行以解除 write 阻塞
        }
    }
}