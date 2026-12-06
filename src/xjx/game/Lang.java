package xjx.game;

import java.awt.Font;

/**
 * 多语言支持：默认英文，可在开始界面切换为中文。
 * 调用 Lang.t("English", "中文") 即可按当前语言取文案。
 */
public class Lang {
    public static final int EN = 0;//英文
    public static final int ZH = 1;//中文
    private static int current = EN;//默认英文模式

    /** 设置当前语言 */
    public static void set(int lang) {
        current = lang;
    }

    /** 获取当前语言 */
    public static int get() {
        return current;
    }

    /** 当前是否为中文 */
    public static boolean isZh() {
        return current == ZH;
    }

    /** 按当前语言返回对应文案 */
    public static String t(String en, String zh) {
        return current == ZH ? zh : en;
    }

    /** 统一字体，保证中英文在不同语言下字形一致 */
    public static Font font(int style, int size) {
        return new Font("微软雅黑", style, size);
    }
}