package xjx.game;

import java.awt.*;
import javax.swing.*;

public class Help extends JDialog {
    private static final long serialVersionUID = 4693799019369193520L;
    private JPanel contentPane;
    private Font f = new Font("微软雅黑",Font.PLAIN,15);
    private JScrollPane scroll;

    public Help() {
        setTitle(Lang.t("How to Play", "玩法说明"));//设置窗体标题
        Image img=Toolkit.getDefaultToolkit().getImage("image//title.png");//窗口图标
        setIconImage(img);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setModal(true);//设置为模态窗口
        setSize(410,380);
        setResizable(false);
        setLocationRelativeTo(null);
        contentPane = new JPanel();// 创建内容面板
        contentPane.setLayout(new BorderLayout(0, 0));
        setContentPane(contentPane);
        ShadePanel shadePanel = new ShadePanel();// 创建渐变背景面板
        contentPane.add(shadePanel, BorderLayout.CENTER);// 添加面板到窗体内容面板
        shadePanel.setLayout(null);

        String zhText = "贪吃蛇游戏（Snake Game）操作说明如下：\n\n" +
                "通过键盘上的方向键或者WASD键来控制贪吃蛇的前进。\n\n" +
                "在游戏界面按ESC键可以直接重新开始游戏，按空格键可以实现暂停和开始。\n\n" +
                "菜单栏的设置菜单可以更改贪吃蛇头部图片、身体图片、速度、背景，" +
                "设置网格和边框是否可见，以及切换单人/对抗模式。\n\n" +
                "游戏界面右边会显示你的当前长度、得分、食物数量，以及历史最高分和当前难度。\n\n" +
                "游戏中有多种食物，它们对应的分值不同，出现的概率也不同；食物存活一段时间后会自动消失并刷新。\n\n" +
                "场上还有炸弹，吃到会直接淘汰；还有可以推动的箱子，推着走会明显变慢。\n\n" +
                "开局可以选择休闲/标准/困难三档难度，难度会影响起手速度、炸弹概率和场上食物数量。\n\n" +
                "AI蛇通过A*算法寻路，会主动避开炸弹、箱子和死角。\n\n" +
                "每局结束成绩会并入本地历史榜，菜单栏“战绩 → 历史记录”可以查看历史前五的成绩。\n\n";

        String enText = "How to play Snake Game:\n\n" +
                "Use the arrow keys or W A S D to steer your snake.\n\n" +
                "Press ESC to restart immediately. Press SPACE to pause and resume.\n\n" +
                "The Settings menu lets you change the head and body skin, speed, background, " +
                "show or hide the grid and the border, and switch between solo and battle mode.\n\n" +
                "The right panel shows your length, score, food count, all-time best score and current level.\n\n" +
                "Foods have different values and spawn chances. Each food disappears after a while and is replaced.\n\n" +
                "Bombs on the board kill you instantly; boxes can be pushed, and pushing slows you down.\n\n" +
                "Choose Casual / Normal / Hard at start; the level changes start speed, bomb rate and food count.\n\n" +
                "The AI snake uses A* pathfinding and avoids bombs, boxes and dead ends.\n\n" +
                "Each game's score joins the local board; open Records - Score History to see the top five.\n\n";

        JTextArea J1 = new JTextArea(Lang.t(enText, zhText));
        J1.setFocusable(false);
        J1.setFont(f);
        J1.setEditable(false);
        J1.setOpaque(false);//背景透明
        J1.setLineWrap(true);

        scroll = new JScrollPane(J1,JScrollPane.VERTICAL_SCROLLBAR_ALWAYS, JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setBorder(BorderFactory.createTitledBorder(Lang.t("How to play", "玩法说明")));
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);//JScrollPane设置成透明需加上这一行
        shadePanel.add(scroll);
        scroll.setBounds(10, 10, 385, 330);

        setVisible(true);
    }

    public static void main(String[] args) {
        new Help();
    }
}