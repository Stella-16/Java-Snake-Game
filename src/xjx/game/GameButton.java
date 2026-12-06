package xjx.game;

import javax.swing.JButton;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * 圆角木牌风格按钮：与开始界面风格统一。
 * 米黄色渐变填充 + 深棕描边 + 内高光，悬停变亮、按下变暗，用于开始/语言/模式/角色等所有选择框。
 */
public class GameButton extends JButton {
    private static final Color FILL_TOP = new Color(0xF9, 0xE2, 0xBC);
    private static final Color FILL_BOTTOM = new Color(0xEF, 0xC6, 0x8B);
    private static final Color FILL_TOP_HOVER = new Color(0xFF, 0xF0, 0xD3);
    private static final Color FILL_BOTTOM_HOVER = new Color(0xF7, 0xD5, 0x9E);
    private static final Color FILL_TOP_PRESS = new Color(0xE5, 0xC2, 0x8E);
    private static final Color FILL_BOTTOM_PRESS = new Color(0xD9, 0xAF, 0x76);
    private static final Color BORDER = new Color(0x8A, 0x5A, 0x2B);
    private static final Color TEXT = new Color(0x6B, 0x41, 0x18);

    public GameButton(String text) {
        super(text);
        setFont(Lang.font(Font.BOLD, 18));
        setForeground(TEXT);
        setContentAreaFilled(false);//背景自绘
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        //点击时播放可爱的按键音（所有使用该按钮的界面统一生效）
        addActionListener(e -> Sfx.play("music//key.wav"));
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int w = getWidth(), h = getHeight();
        int arc = Math.min(14, h / 2);

        //投影
        g.setColor(new Color(0, 0, 0, 45));
        g.fillRoundRect(3, 4, w - 6, h - 6, arc, arc);

        //主体渐变
        boolean hover = getModel().isRollover();
        boolean press = getModel().isPressed();
        Color top = press ? FILL_TOP_PRESS : hover ? FILL_TOP_HOVER : FILL_TOP;
        Color bottom = press ? FILL_BOTTOM_PRESS : hover ? FILL_BOTTOM_HOVER : FILL_BOTTOM;
        g.setPaint(new GradientPaint(0, 0, top, 0, h, bottom));
        g.fillRoundRect(0, 0, w - 4, h - 4, arc, arc);

        //外描边
        g.setColor(BORDER);
        g.setStroke(new BasicStroke(3f));
        g.drawRoundRect(1, 1, w - 6, h - 6, arc, arc);

        //内高光
        g.setColor(new Color(255, 255, 255, 130));
        g.setStroke(new BasicStroke(1.4f));
        g.drawRoundRect(5, 5, w - 14, h - 14, Math.max(4, arc - 4), Math.max(4, arc - 4));

        g.dispose();
        super.paintComponent(g0);//只绘制文字
    }
}