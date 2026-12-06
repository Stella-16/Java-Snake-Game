package xjx.game;

import javax.imageio.ImageIO;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Point;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * 破纪录战绩卡：一局刷新纪录后弹出，展示分数、吃掉食物、存活时间、蛇身长度。
 * 蛇头贴图跟随玩家选择的角色皮肤，中庭光效（光芒旋转 + 光环呼吸 + 星星闪烁）由定时器驱动。
 */
public class RecordCard extends JDialog {

    private static final int CW = 680;          //卡片宽（设计稿坐标）
    private static final int CH = 790;          //卡片高（设计稿坐标）
    private static final int MG = 10;           //卡片外边距（窗口留一点深色底，圆角更自然）
    private static final double SCALE = 2.0 / 3.0;//整体缩到设计稿的 2/3，弹窗不至于占满屏幕

    private static int sx(double v) {
        return (int) Math.round(v * SCALE);
    }

    private static int sy(double v) {
        return (int) Math.round(v * SCALE);
    }

    private final Scene game;
    private final int score, eaten, length, rank, mode, headIdx;
    private final String lived;
    private final JPanel canvas;
    private Image avatar;
    private Timer anim;
    private double phase = 0;//动画相位，驱动光芒旋转与光环呼吸

    public RecordCard(Scene owner, int score, int eaten, String lived, int length, int rank, int mode, int headIdx) {
        super(owner, false);
        this.game = owner;
        this.score = score;
        this.eaten = eaten;
        this.lived = lived;
        this.length = length;
        this.rank = rank;
        this.mode = mode;
        this.headIdx = headIdx;

        setUndecorated(true);
        setAlwaysOnTop(true);
        setResizable(false);

        canvas = new JPanel() {
            @Override
            protected void paintComponent(Graphics g1) {
                Graphics2D g = (Graphics2D) g1;
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.setColor(new Color(0x07, 0x0E, 0x1C));
                g.fillRect(0, 0, getWidth(), getHeight());
                g.scale(SCALE, SCALE);//按设计稿坐标绘制，整体缩放到目标尺寸
                drawCard(g);
            }
        };
        canvas.setPreferredSize(new Dimension(sx(CW + MG * 2), sy(CH + MG * 2)));
        canvas.setFocusable(true);
        canvas.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) closeAndRestart();
            }
        });
        //点击底部提示条（或卡片任意处）都能重开，避免键盘焦点没落上时卡住
        canvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getY() > sy(690 + MG)) closeAndRestart();
            }
        });

        setContentPane(canvas);
        pack();
        setLocationRelativeTo(owner);

        //ESC 绑定在根面板上，窗口内任何控件有焦点都能响应，不依赖画布是否拿到焦点
        getRootPane().getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "closeCard");
        getRootPane().getActionMap().put("closeCard", new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                closeAndRestart();
            }
        });

        loadAvatar();

        anim = new Timer(40, e -> {
            phase += 0.05;
            canvas.repaint();
        });
        anim.start();

        setVisible(true);
        //窗口显示后再抢一次焦点，保证键盘事件直接落到卡片上
        javax.swing.SwingUtilities.invokeLater(() -> {
            canvas.requestFocusInWindow();
            toFront();
        });
    }

    /** 关闭卡片并直接开下一局 */
    private void closeAndRestart() {
        stopAnime();
        dispose();
        if (game != null) game.restart();
    }

    public void stopAnime() {
        if (anim != null && anim.isRunning()) anim.stop();
    }

    /** 蛇头贴图：优选正面像 faceN.png，缺图时退回游戏内侧面 headN.png，保证不同角色显示不同形象 */
    private void loadAvatar() {
        try {
            File f = new File("head//face" + headIdx + ".png");
            if (!f.exists()) f = new File("head//head" + headIdx + ".png");
            BufferedImage src = ImageIO.read(f);
            if (src == null) return;
            BufferedImage dst = new BufferedImage(190, 190, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = dst.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.drawImage(src, 0, 0, 190, 190, null);
            g2.dispose();
            avatar = dst;
        } catch (Exception ignored) {
        }
    }

    private void drawCard(Graphics2D g) {
        int cx = MG, cy = MG;
        int centerX = cx + CW / 2;

        //投影
        g.setColor(new Color(0, 0, 0, 120));
        g.fillRoundRect(cx + 5, cy + 9, CW, CH, 30, 30);

        //卡面：深蓝渐变
        g.setPaint(new GradientPaint(0, cy, new Color(0x0B, 0x1B, 0x36), 0, cy + CH, new Color(0x1C, 0x33, 0x5C)));
        g.fillRoundRect(cx, cy, CW, CH, 30, 30);

        //金色描边 + 内衬细线
        g.setStroke(new BasicStroke(3f));
        g.setColor(new Color(0xF2, 0xC1, 0x4E));
        g.drawRoundRect(cx, cy, CW, CH, 30, 30);
        g.setStroke(new BasicStroke(1f));
        g.setColor(new Color(255, 233, 176, 140));
        g.drawRoundRect(cx + 8, cy + 8, CW - 16, CH - 16, 22, 22);

        //四角装饰线
        g.setStroke(new BasicStroke(3f));
        g.setColor(new Color(0xF7, 0xD8, 0x8A));
        int len = 26, off = 18;
        int[][] corners = {{cx + off, cy + off, 1, 1}, {cx + CW - off, cy + off, -1, 1},
                {cx + off, cy + CH - off, 1, -1}, {cx + CW - off, cy + CH - off, -1, -1}};
        for (int[] c : corners) {
            g.drawLine(c[0], c[1], c[0] + c[2] * len, c[1]);
            g.drawLine(c[0], c[1], c[0], c[1] + c[3] * len);
        }

        //左上：模式标签
        String modeTag = Lang.t("Snake · ", "贪吃蛇 · ")
                + (mode == 2 ? Lang.t("Battle", "对抗模式") : Lang.t("Solo", "单人模式"));
        g.setFont(new Font("微软雅黑", Font.BOLD, 16));
        FontMetrics fmt = g.getFontMetrics();
        int pw = fmt.stringWidth(modeTag) + 34, ph = 34;
        int px = cx + 34, py = cy + 34;
        g.setColor(new Color(14, 30, 58, 235));
        g.fillRoundRect(px, py, pw, ph, ph, ph);
        g.setStroke(new BasicStroke(1.6f));
        g.setColor(new Color(242, 193, 78, 185));
        g.drawRoundRect(px, py, pw, ph, ph, ph);
        g.setColor(new Color(255, 224, 154));
        g.drawString(modeTag, px + 17, py + 23);

        //右上：名次徽章
        String rankTag = "TOP " + rank;
        g.setFont(new Font("微软雅黑", Font.BOLD, 16));
        FontMetrics fmr = g.getFontMetrics();
        int rw = fmr.stringWidth(rankTag) + 34, rh = 34;
        int rx = cx + CW - 34 - rw, ry = cy + 34;
        g.setPaint(new GradientPaint(0, ry, new Color(255, 231, 163), 0, ry + rh, new Color(240, 168, 46)));
        g.fillRoundRect(rx, ry, rw, rh, rh, rh);
        g.setColor(new Color(0x5C, 0x33, 0x08));
        g.drawString(rankTag, rx + 17, ry + 23);

        //小标题
        g.setFont(new Font("微软雅黑", Font.BOLD, 22));
        g.setColor(new Color(0xE8, 0xDC, 0xC2));
        String title = Lang.t("This Round", "本局战绩");
        FontMetrics fmt2 = g.getFontMetrics();
        g.drawString(title, centerX - fmt2.stringWidth(title) / 2, cy + 116);

        //大分数（位数多时自动缩字号）+ 单位
        String scoreStr = "" + score;
        int fontSize = scoreStr.length() >= 5 ? 82 : (scoreStr.length() == 4 ? 96 : 108);
        g.setFont(new Font("微软雅黑", Font.BOLD, fontSize));
        FontMetrics fms = g.getFontMetrics();
        int sw = fms.stringWidth(scoreStr);
        String unit = Lang.t(" pts", " 分");
        FontMetrics fmu = g.getFontMetrics(new Font("微软雅黑", Font.BOLD, 30));
        int uw = fmu.stringWidth(unit);
        int sx = centerX - (sw + uw) / 2;
        int sBase = cy + 248;

        g.setColor(new Color(0, 0, 0, 110));
        g.drawString(scoreStr, sx + 4, sBase + 6);
        g.setPaint(new GradientPaint(0, sBase - fontSize * 0.85f, new Color(255, 246, 201), 0, sBase + 8, new Color(232, 145, 34)));
        g.drawString(scoreStr, sx, sBase);

        g.setFont(new Font("微软雅黑", Font.BOLD, 30));
        g.setColor(new Color(255, 217, 122));
        g.drawString(unit, sx + sw, sBase - 6);

        //破纪录横幅
        String banner = Lang.t("New Personal Best!", "打破个人纪录！");
        g.setFont(new Font("微软雅黑", Font.BOLD, 22));
        FontMetrics fmb = g.getFontMetrics();
        int bwi = fmb.stringWidth(banner) + 68, bhe = 46;
        int bx = centerX - bwi / 2, by = cy + 278;
        g.setPaint(new GradientPaint(0, by, new Color(255, 236, 176), 0, by + bhe, new Color(243, 169, 51)));
        g.fillRoundRect(bx, by, bwi, bhe, bhe, bhe);
        g.setColor(new Color(0x5A, 0x32, 0x08));
        g.drawString(banner, bx + 34, by + 31);

        //中庭光效：光芒旋转 + 光环呼吸
        int avCx = centerX, avCy = cy + 446;
        double breath = Math.sin(phase);//-1..1 的呼吸节律
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 20; i++) {
            double ang = Math.toRadians(i * 18 + 9 + phase * 26);
            int r1 = 82;
            int r2 = (int) (i % 2 == 0 ? 132 + 10 * breath : 112 + 6 * breath);
            g.setColor(new Color(255, 225, 153, i % 2 == 0 ? 150 : 85));
            g.drawLine((int) (avCx + Math.cos(ang) * r1), (int) (avCy + Math.sin(ang) * r1),
                    (int) (avCx + Math.cos(ang) * r2), (int) (avCy + Math.sin(ang) * r2));
        }

        float glowR = 126f + 6 * (float) breath;
        g.setPaint(new RadialGradientPaint(new Point2D.Float(avCx, avCy), glowR,
                new float[]{0f, 0.62f, 1f},
                new Color[]{new Color(255, 236, 176, 125), new Color(255, 222, 140, 55), new Color(255, 222, 140, 0)}));
        g.fillOval((int) (avCx - glowR), (int) (avCy - glowR), (int) (glowR * 2), (int) (glowR * 2));

        //旋转的细弧线，让光效更有动感
        g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(255, 240, 190, 120));
        for (int i = 0; i < 3; i++) {
            int a0 = (int) (phase * 60 + i * 120);
            g.drawArc(avCx - 99, avCy - 99, 198, 198, -a0, 70);
        }

        g.setStroke(new BasicStroke(4f));
        g.setColor(new Color(255, 243, 201, 175));
        g.drawOval(avCx - 94, avCy - 94, 188, 188);

        if (avatar != null) g.drawImage(avatar, avCx - 95, avCy - 95, 190, 190, null);

        //闪动的星星
        drawStar(g, avCx - 150, avCy - 46, 10, 0.35f + 0.5f * (float) Math.abs(Math.sin(phase)), 0);
        drawStar(g, avCx + 152, avCy - 30, 8, 0.35f + 0.45f * (float) Math.abs(Math.sin(phase + 1.1)), 0);
        drawStar(g, avCx - 120, avCy + 66, 6, 0.3f + 0.4f * (float) Math.abs(Math.sin(phase + 2.2)), 0);
        drawStar(g, avCx + 128, avCy + 60, 7, 0.3f + 0.45f * (float) Math.abs(Math.sin(phase + 3.3)), 0);

        //战绩面板：吃掉食物 / 存活时间 / 蛇身长度
        int pnX = cx + 40, pnY = cy + 552, pnW = CW - 80, pnH = 130;
        g.setColor(new Color(8, 18, 36, 235));
        g.fillRoundRect(pnX, pnY, pnW, pnH, 20, 20);
        g.setStroke(new BasicStroke(1.4f));
        g.setColor(new Color(46, 72, 116));
        g.drawRoundRect(pnX, pnY, pnW, pnH, 20, 20);

        String[] vals = {"" + eaten, lived, "" + length};
        String[] labs = {Lang.t("Foods Eaten", "吃掉食物"), Lang.t("Survived", "存活时间"), Lang.t("Body Length", "蛇身长度")};
        Color[] cols = {new Color(255, 211, 77), new Color(111, 227, 225), new Color(255, 160, 92)};
        int cellW = pnW / 3;
        for (int i = 0; i < 3; i++) {
            int ccx = pnX + cellW * i + cellW / 2;
            g.setFont(new Font("微软雅黑", Font.BOLD, 36));
            FontMetrics fmv = g.getFontMetrics();
            g.setColor(cols[i]);
            g.drawString(vals[i], ccx - fmv.stringWidth(vals[i]) / 2, pnY + 62);

            g.setFont(new Font("微软雅黑", Font.PLAIN, 15));
            FontMetrics fml = g.getFontMetrics();
            g.setColor(new Color(0x9F, 0xB0, 0xC8));
            g.drawString(labs[i], ccx - fml.stringWidth(labs[i]) / 2, pnY + 96);
        }
        g.setColor(new Color(36, 58, 94));
        g.setStroke(new BasicStroke(1f));
        g.drawLine(pnX + cellW, pnY + 24, pnX + cellW, pnY + pnH - 24);
        g.drawLine(pnX + cellW * 2, pnY + 24, pnX + cellW * 2, pnY + pnH - 24);

        //底部提示（点击重开）
        String foot = Lang.t("Press Esc or click here to play again", "按 Esc 或点这里再来一局");
        g.setFont(new Font("微软雅黑", Font.BOLD, 17));
        FontMetrics fmf = g.getFontMetrics();
        int fw = fmf.stringWidth(foot) + 56, fh = 40;
        int fx = centerX - fw / 2, fy = cy + 700;
        g.setPaint(new GradientPaint(0, fy, new Color(20, 39, 70), 0, fy + fh, new Color(13, 26, 48)));
        g.fillRoundRect(fx, fy, fw, fh, fh, fh);
        g.setStroke(new BasicStroke(1.4f));
        g.setColor(new Color(242, 193, 78, 200));
        g.drawRoundRect(fx, fy, fw, fh, fh, fh);
        g.setColor(new Color(255, 217, 122));
        g.drawString(foot, fx + 28, fy + 27);
    }

    /** 四角星：外发光 + 实心 */
    private void drawStar(Graphics2D g, int cx, int cy, int r, float alpha, int unused) {
        if (alpha <= 0.02f) return;
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), r * 2.6f,
                new float[]{0f, 1f},
                new Color[]{new Color(255, 248, 214, (int) (170 * alpha)), new Color(255, 248, 214, 0)}));
        g.fillOval(cx - (int) (r * 2.6f), cy - (int) (r * 2.6f), (int) (r * 5.2f), (int) (r * 5.2f));

        g.setColor(new Color(255, 255, 255, (int) (235 * alpha)));
        java.awt.geom.Path2D p = new java.awt.geom.Path2D.Double();
        p.moveTo(cx, cy - r);
        p.lineTo(cx + r * 0.28, cy - r * 0.28);
        p.lineTo(cx + r, cy);
        p.lineTo(cx + r * 0.28, cy + r * 0.28);
        p.lineTo(cx, cy + r);
        p.lineTo(cx - r * 0.28, cy + r * 0.28);
        p.lineTo(cx - r, cy);
        p.lineTo(cx - r * 0.28, cy - r * 0.28);
        p.closePath();
        g.fill(p);
    }
}
