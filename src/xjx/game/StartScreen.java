package xjx.game;

import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Frame;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

/**
 * 开始界面：彩虹云朵背景 + 会跳动的游戏名称 + Language / Game Start 两个木牌按钮。
 * 默认英文，点击 Language 可切换中文（界面文字立即随之变化）。
 * 播放独立的开始界面背景音乐；点击 Game Start 时播放开场音效，再进入游戏。
 */
public class StartScreen extends JDialog implements ActionListener {
    private static Bgm menuBgm;//开始界面音乐（选择模式、选择角色期间一直沿用，进入游戏后才停止）
    private GameButton langBtn;
    private GameButton startBtn;
    private JPanel root;
    private boolean started = false;//是否已点击开始，供主程序判断
    private double time = 0;//动画计时（秒）
    private final Timer animTimer;//界面动画定时器

    public StartScreen() {
        super((Frame) null, "Snake Game", true);
        setSize(900, 620);
        setResizable(false);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        //开始界面音乐（直接使用 menu.wav 原始录音）；选择模式、选择角色期间继续播放，进入游戏后才切换
        if (menuBgm == null) {
            menuBgm = new Bgm("music//menu.wav");
            menuBgm.start();
        }

        root = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                drawScene((Graphics2D) g);
            }
        };
        root.setLayout(null);
        setContentPane(root);

        int btnW = 250, btnH = 54;
        int x = (900 - btnW) / 2;

        langBtn = new GameButton(Lang.t("Language", "语言"));
        langBtn.setBounds(x, 340, btnW, btnH);
        langBtn.addActionListener(e -> openLanguageDialog());
        root.add(langBtn);

        startBtn = new GameButton(Lang.t("Game Start", "开始游戏"));
        startBtn.setBounds(x, 414, btnW, btnH);
        startBtn.addActionListener(e -> startGame());
        root.add(startBtn);

        //标题与背景的动画：每 33ms 刷新一次
        animTimer = new Timer(33, this);
        animTimer.start();
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        time += 0.033;
        root.repaint();
    }

    /** 点击开始：保留开始界面音乐继续播放，直接进入游戏（选模式、选角色时听起来是连续的） */
    private void startGame() {
        if (started) return;
        started = true;
        langBtn.setEnabled(false);
        startBtn.setEnabled(false);
        animTimer.stop();
        dispose();
    }

    /** 开始界面音乐对象，供游戏开始后停止 */
    public static Bgm getMenuBgm() {
        return menuBgm;
    }

    /** 用户是否点击了“开始游戏” */
    public boolean isStarted() {
        return started;
    }

    /** 语言选择弹窗：同样使用木牌按钮，选完立即刷新界面文字 */
    private void openLanguageDialog() {
        JDialog dlg = new JDialog(this, Lang.t("Language", "语言"), true);
        dlg.setSize(420, 260);
        dlg.setResizable(false);
        dlg.setLocationRelativeTo(this);

        JPanel panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setPaint(new GradientPaint(0, 0, new Color(0xCF, 0xEC, 0xFF), 0, getHeight(), new Color(0xEC, 0xF9, 0xFF)));
                g2.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        panel.setLayout(null);

        GameButton en = new GameButton("English");
        en.setBounds(70, 50, 280, 50);
        en.addActionListener(e -> {
            Lang.set(Lang.EN);
            refreshTexts();
            dlg.dispose();
        });
        panel.add(en);

        GameButton zh = new GameButton("中文");
        zh.setBounds(70, 122, 280, 50);
        zh.addActionListener(e -> {
            Lang.set(Lang.ZH);
            refreshTexts();
            dlg.dispose();
        });
        panel.add(zh);

        dlg.add(panel);
        dlg.setVisible(true);
    }

    /** 语言切换后刷新按钮文字与标题 */
    private void refreshTexts() {
        langBtn.setText(Lang.t("Language", "语言"));
        startBtn.setText(Lang.t("Game Start", "开始游戏"));
        setTitle(Lang.t("Snake Game", "贪吃蛇游戏"));
        root.repaint();
    }

    /** 绘制天空、彩虹、飘动的云朵、闪动的星点与跳动的标题 */
    private void drawScene(Graphics2D g) {
        int w = getWidth(), h = getHeight();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        //天空渐变
        g.setPaint(new GradientPaint(0, 0, new Color(0xBB, 0xE3, 0xFF), 0, h, new Color(0xEA, 0xF8, 0xFF)));
        g.fillRect(0, 0, w, h);

        //彩虹
        Color[] rainbow = {
                new Color(255, 154, 162), new Color(255, 201, 139), new Color(255, 243, 160),
                new Color(182, 229, 168), new Color(168, 216, 248), new Color(201, 174, 232)
        };
        int cx = w / 2, cy = 300, base = 260;
        g.setStroke(new BasicStroke(20, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < rainbow.length; i++) {
            int r = base - i * 20;
            g.setColor(new Color(rainbow[i].getRed(), rainbow[i].getGreen(), rainbow[i].getBlue(), 190));
            g.drawArc(cx - r, cy - r, r * 2, r * 2, 25, 130);
        }

        //飘动的云朵
        drawCloud(g, drift(90, 14), 120, 1.15);
        drawCloud(g, drift(640, 9), 90, 1.0);
        drawCloud(g, drift(40, 11), 420, 0.95);
        drawCloud(g, drift(700, 16), 430, 1.1);
        drawCloud(g, drift(380, 7), 60, 0.75);

        //闪烁的星点
        double[] phase = {0.0, 1.4, 2.6, 3.9, 5.1};
        int[][] stars = {{210, 210, 7}, {690, 230, 6}, {330, 140, 5}, {590, 320, 6}, {150, 300, 5}};
        for (int i = 0; i < stars.length; i++) {
            double k = 0.6 + 0.4 * Math.sin(time * 3 + phase[i]);
            drawSparkle(g, stars[i][0], stars[i][1], (int) (stars[i][2] * k), (int) (255 * (0.45 + 0.55 * k)));
        }

        //跳动的游戏标题
        drawTitle(g);
    }

    /** 云朵水平漂移：超出画面后从另一侧重新进入 */
    private int drift(int baseX, int speed) {
        int w = getWidth();
        int x = (int) ((baseX + time * speed) % (w + 320)) - 160;
        return x;
    }

    /** 画一朵蓬松的云 */
    private void drawCloud(Graphics2D g, int x, int y, double scale) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.translate(x, y);
        g2.scale(scale, scale);
        g2.setColor(new Color(255, 255, 255, 235));
        g2.fillOval(0, 20, 90, 55);
        g2.fillOval(40, 0, 75, 70);
        g2.fillOval(90, 18, 80, 58);
        g2.fillOval(150, 25, 70, 50);
        g2.setColor(new Color(235, 245, 255, 220));
        g2.fillOval(10, 55, 200, 22);
        g2.dispose();
    }

    /** 画一个四角星点 */
    private void drawSparkle(Graphics2D g, int x, int y, int r, int alpha) {
        g.setColor(new Color(255, 255, 255, alpha));
        g.fillPolygon(new int[]{x, x + r / 2, x, x - r / 2}, new int[]{y - r, y, y + r, y}, 4);
        g.fillPolygon(new int[]{x - r, x, x + r, x}, new int[]{y, y - r / 2, y, y + r / 2}, 4);
    }

    /** 画会跳动的游戏标题：每个字上下浮动、颜色循环变化，带深色描边 */
    private void drawTitle(Graphics2D g) {
        String title = Lang.t("Snake Game", "贪吃蛇游戏");
        Font f = Lang.font(Font.BOLD, Lang.isZh() ? 68 : 62);
        g.setFont(f);
        FontMetrics fm = g.getFontMetrics();
        int tw = fm.stringWidth(title);
        double x = (getWidth() - tw) / 2.0;
        int baseY = 250;

        for (int i = 0; i < title.length(); i++) {
            String ch = title.substring(i, i + 1);
            if (ch.equals(" ")) {
                x += fm.stringWidth(ch);
                continue;
            }
            //每个字有独立的相位，形成波浪式跳动
            double bob = Math.sin(time * 3.2 + i * 0.7) * 9;
            //颜色按字母顺序依次排开，缓慢循环，形成彩虹字
            float hue = (float) ((i * 0.11 + time * 0.05) % 1.0);
            Color c = Color.getHSBColor(hue, 0.38f, 1.0f);

            //描边
            g.setColor(new Color(0x33, 0x33, 0x55));
            for (int dx = -3; dx <= 3; dx += 2) {
                for (int dy = -3; dy <= 3; dy += 2) {
                    g.drawString(ch, (float) x + dx, (float) (baseY + bob) + dy);
                }
            }
            //填充
            g.setColor(c);
            g.drawString(ch, (float) x, (float) (baseY + bob));

            x += fm.stringWidth(ch);
        }
    }
}

