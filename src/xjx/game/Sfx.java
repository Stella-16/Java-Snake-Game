package xjx.game;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import java.io.File;
import java.util.HashMap;

/**
 * 短音效播放器：同一条音效只加载一次并缓存，重复触发时从头重播。
 * 用于按键提示音等高频短音，避免每次都新建线程。
 */
public class Sfx {
    private static final HashMap<String, Clip> CACHE = new HashMap<>();//音效缓存

    /** 播放指定音频文件；文件缺失或设备不可用时静默跳过 */
    public static void play(String path) {
        try {
            Clip clip = CACHE.get(path);
            if (clip == null) {
                AudioInputStream in = AudioSystem.getAudioInputStream(new File(path));
                clip = AudioSystem.getClip();
                clip.open(in);
                CACHE.put(path, clip);
            }
            if (clip.isRunning()) clip.stop();
            clip.setFramePosition(0);
            clip.start();
        } catch (Exception e) {
            //忽略：不影响游戏进行
        }
    }
}