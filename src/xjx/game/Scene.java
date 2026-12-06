package xjx.game;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.io.*;
import java.util.*;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.swing.*;

import xjx.snake.*;

/**
 * Snake Game 主窗体。
 * 负责地图、纯色背景、可推动箱子、食物刷新、游戏计时器、菜单栏与右侧信息栏的整体编排，
 * 并持有玩家蛇（PlayerSnake）、AI 蛇（AISnake）与食物集合（Foodset），驱动游戏主循环。
 */
public class Scene extends JFrame{
    //UI相关变量
    private final Font f = new Font("微软雅黑",Font.PLAIN,17);
    private final Font f2 = new Font("微软雅黑",Font.PLAIN,14);
    private JRadioButtonMenuItem[] modeItems;
    private JRadioButtonMenuItem[] speedItems;
    private JRadioButtonMenuItem[] headItems;
    private JRadioButtonMenuItem[] bodyItems;
    private JLabel background_label;
    private JPanel paintPanel;//画板，画线条用的
    //信息栏标签：文案随开始界面所选语言变化（默认英文）
    private final JLabel label  = new JLabel(Lang.t("Length:", "长度："));
    private final JLabel label2 = new JLabel(Lang.t("Time:", "时间："));
    private final JLabel label3 = new JLabel(Lang.t("Score:", "得分："));
    private final JLabel label4 = new JLabel(Lang.t("Foods:", "食物："));
    private final JLabel label6 = new JLabel(Lang.t("AI Length:", "AI 长度："));
    private final JLabel label7 = new JLabel(Lang.t("Food Pos:", "食物坐标："));
    private final JLabel label8 = new JLabel(Lang.t("Status:", "状态："));
    private final JLabel label9 = new JLabel(Lang.t("Best:", "最高分："));
    private final JLabel label10 = new JLabel(Lang.t("Level:", "难度："));
    private final JLabel FoodCoor = new JLabel("");
    private final JLabel AILength = new JLabel("1");
    private final JLabel Length = new JLabel("1");
    private final JLabel Score = new JLabel("0");
    private final JLabel Time = new JLabel("");
    private final JLabel Amount = new JLabel("0");
    private final JLabel Status = new JLabel("eating");
    private final JLabel Best = new JLabel("0");
    private final JLabel Level = new JLabel("");

    private final HashMap<String, JLabel> infos = new HashMap<>();
    private final HashMap<Integer, JLabel> walls = new HashMap<>();
    private final HashMap<Integer, JLabel> boxes = new HashMap<>();//可推动的箱子
    private final JPanel p = new JPanel();
    private Timer timer;

    private static final Color[] BG_COLORS = {
            new Color(38, 42, 50),  //深灰蓝
            new Color(31, 46, 38),  //深墨绿
            new Color(34, 42, 58),  //深蓝
            new Color(46, 39, 35),  //深棕灰
            new Color(42, 37, 48)   //深紫灰
    };
    private int bgIndex = 0;                                  //当前纯色背景序号
    private static final int BOX_SPAWN_COUNT = 2;//无墙地图上随机生成的箱子数量（减少数量，避免挡路）

    public boolean pause = true;
    public boolean quit = false;
    public boolean die = false;
    public boolean ai_die = false;
    private boolean show_grid = true;       //标记是否显示界面上的网格线，默认显示
    private boolean show_padding = true;    //标记是否显示界面上的边框线，默认显示

    private PlayerSnake snake;
    private AISnake ai;
    private Foodset food;
    private Bgm bgm;//背景音乐

    //吃到食物时的 "+分数" 与星星特效
    private final java.util.List<ScoreFx> scoreFxs = new java.util.ArrayList<>();
    private javax.swing.Timer scoreFxTimer;
    private static final long SCORE_FX_DURATION = 900;//特效持续时长(ms)

    /** 获取背景音乐对象，供菜单开关 */
    public Bgm getBgm(){
        return bgm;
    }

    private static final int SCORE_PER_BACKGROUND = 50;       //每累计 50 分换一次背景
    private int nextBgScore = SCORE_PER_BACKGROUND;           //下一次换背景的分数门槛
    private int chosenHead = 0;                               //开局选定的蛇头序号
    private int speedIndex = 1;                               //当前速度档位序号，默认“行走”
    private static final int SPEED_DEFAULT_INDEX = 1;         //每局开始时的统一初始速度档（Walk=500ms），保证各局起手速度一致
    private final int[] speedDelay = {600, 500, 200, 100};    //四档速度对应的刷新间隔(ms)
    private int difficulty = 1;                               //难度：0=休闲 1=标准 2=困难
    private boolean newRecord = false;                        //本局是否刷新了最高分
    private int newRank = -1;                                 //本局在历史榜上的名次（-1 表示未上榜）
    private int eatenCount = 0;                               //本局吃掉的普通食物个数
    private long roundStartAt = System.currentTimeMillis();    //本局开始计时点
    private long pausedTotal = 0L;                            //本局累计暂停时长（毫秒）
    private long pauseAt = 0L;                                //本次暂停开始时刻，0 表示当前不在暂停
    private RecordCard recordCardDialog;                      //破纪录弹出的战绩卡
    private static final double[] BOMB_RATE = {0.05, 0.08, 0.14};//各难度下炸弹出现概率
    private javax.swing.Timer clickTimer;                     //连击判定计时器，用于区分双击/三击
    private int clickCount = 0;                                //本次连击累计点击次数
    public final int pixel_per_unit = 31;       //每个网格的像素数目
    public final int pixel_rightBar = 110;      //右边信息栏的宽度(像素)
    public final int padding = 5;               //内边框宽度

    private String mapFile;                     //游戏地图文件路径
    private int[][] gameMap;                    //map数组标记当前地图的使用情况
    /*0表示空闲（道路）
     *1表示玩家蛇身体节点
     *2表示食物
     *3表示障碍物
     *4表示AI蛇身体结点
     */

    public int gameMode = 0;                   //游戏模式
    /*0表示只有player snake
    * 1表示只有ai snake
    * 2表示player snake 和 ai snake都存在
    * */

    /** 获取当前二维地图（线程安全），地图编码：0=空地 1=玩家蛇身 2=食物 3=砖墙 4=AI蛇身 5=箱子 */
    public synchronized int[][] getMap(){
        return gameMap;
    }

    /** 获取玩家蛇对象，未初始化时返回 null */
    public PlayerSnake getSnake(){
        return snake;
    }

    /** 获取 AI 蛇对象，未初始化时返回 null */
    public AISnake getAISnake(){
        return ai;
    }

    /** 查询指定坐标上食物的种类：-1=无食物，0~4=普通食物，5=炸弹，6~8=汉堡/薯条/鸡块 */
    public int getFoodKind(Pos p){
        return food == null ? -1 : food.getFoodKind(p);
    }

    /** 设置地图上指定格子的编码值 */
    public synchronized void setMap(int i, int j, int e){
        gameMap[i][j] = e;
    }

    /** 尝试把指定格标记为食物(2)：只有该格此刻仍为空地才成功，避免覆盖蛇身/箱子造成穿身 */
    public synchronized boolean tryPlaceFood(Pos p){
        if(p == null || p.x < 0 || p.x >= gameMap.length || p.y < 0 || p.y >= gameMap[0].length) return false;
        if(gameMap[p.x][p.y] != 0) return false;
        gameMap[p.x][p.y] = 2;
        return true;
    }

    public void initMenuBar(){
        //菜单栏
        JMenuBar bar = new JMenuBar();
        bar.setBackground(Color.white);
        setJMenuBar(bar);
        JMenu Settings = new JMenu(Lang.t("Settings", "设置"));
        Settings.setFont(f);
        JMenu Help = new JMenu(Lang.t("Help", "帮助"));
        Help.setFont(f);
        JMenu About = new JMenu(Lang.t("About", "关于"));
        About.setFont(f);
        JMenu Records = new JMenu(Lang.t("Records", "战绩"));
        Records.setFont(f);
        bar.add(Settings);
        bar.add(Records);
        bar.add(Help);
        bar.add(About);

        JMenu change_mode = new JMenu(Lang.t("Mode", "模式"));
        change_mode.setFont(f2);
        JMenu set_head = new JMenu(Lang.t("Head Skin", "蛇头外观"));
        set_head.setFont(f2);
        JMenu set_body = new JMenu(Lang.t("Body Skin", "蛇身外观"));
        set_body.setFont(f2);
        JMenu set_speed= new JMenu(Lang.t("Speed", "速度"));
        set_speed.setFont(f2);
        JMenuItem remove_net= new JMenuItem(Lang.t("Hide Grid", "隐藏网格"));
        remove_net.setFont(f2);
        JMenuItem remove_padding= new JMenuItem(Lang.t("Hide Border", "隐藏边框"));
        remove_padding.setFont(f2);
        JMenuItem musicItem = new JMenuItem(Lang.t("Music: On", "音乐：开"));//背景音乐开关
        musicItem.setFont(f2);

        Settings.add(change_mode);
        Settings.add(set_head);
        Settings.add(set_body);
        Settings.add(set_speed);
        Settings.add(remove_net);
        Settings.add(remove_padding);
        Settings.add(musicItem);

        JMenuItem help = new JMenuItem(Lang.t("Guide...", "玩法说明..."));
        help.setFont(f2);
        Help.add(help);

        JMenuItem history = new JMenuItem(Lang.t("Score History...", "历史记录..."));
        history.setFont(f2);
        history.addActionListener(e -> showHistoryDialog());
        Records.add(history);

        JMenuItem about = new JMenuItem(Lang.t("About...", "关于..."));
        about.setFont(f2);
        About.add(about);

        initWalls();
        initBoxes();

        this.addKeyListener(new MyKeyListener());
        //背景音乐开关：点击在 开/关 之间切换
        musicItem.addActionListener(e -> {
            if(bgm == null) return;
            bgm.toggleMute();
            musicItem.setText(bgm.isMuted() ? Lang.t("Music: Off", "音乐：关") : Lang.t("Music: On", "音乐：开"));
        });
        remove_net.addActionListener(e -> {
            if(!show_grid) {
                show_grid = true;
                remove_net.setText(Lang.t("Hide Grid", "隐藏网格"));
            } else {
                show_grid = false;
                remove_net.setText(Lang.t("Show Grid", "显示网格"));
            }
            paintPanel.repaint();
        });
        remove_padding.addActionListener(e -> {
            if(!show_padding) {
                show_padding = true;
                remove_padding.setText(Lang.t("Hide Border", "隐藏边框"));
            } else {
                show_padding = false;
                remove_padding.setText(Lang.t("Show Border", "显示边框"));
            }
            paintPanel.repaint();
        });

        String[] modes = {Lang.t("Player Only", "仅玩家"), "AI Only", Lang.t("Player vs AI", "玩家 vs AI")};
        modeItems = new JRadioButtonMenuItem[modes.length];
        ButtonGroup modeGroup = new ButtonGroup();
        for(int i = 0; i < modes.length; i ++){
            modeItems[i] = new JRadioButtonMenuItem(modes[i]);
            modeItems[i].setFont(f2);
            modeGroup.add(modeItems[i]);
            if(i == 1) {
                //纯 AI 模式暂不对外提供入口，置灰不可选（内部编号保留，不影响单人/对抗逻辑）
                modeItems[i].setEnabled(false);
            } else {
                change_mode.add(modeItems[i]);
            }
            modeItems[i].addActionListener(e -> {
                for(int j = 0; j < modeItems.length; j++){
                    if(modeItems[j].isSelected()){
                        if(j == gameMode){
                            return;
                        }else{
                            changeGameMode(gameMode, j);
                        }
                    }
                }
            });
        }
        modeItems[gameMode].setSelected(true);
//        modeItems[2].setEnabled(false);

        //设置速度菜单
        String[] speed = {Lang.t("Slow", "龟速"), Lang.t("Walk", "行走"), Lang.t("Run", "奔跑"), Lang.t("Mad", "疯狂")};
        speedItems = new JRadioButtonMenuItem[speed.length];
        ButtonGroup speedGroup = new ButtonGroup();
        for(int i = 0;i < speed.length;i++) {
            speedItems[i] = new JRadioButtonMenuItem(speed[i]);
            speedItems[i].setFont(f2);
            set_speed.add(speedItems[i]);
            speedGroup.add(speedItems[i]);
            speedItems[i].addActionListener(e -> {
                if(snake == null) return;//仅AI模式时没有玩家蛇，直接返回
                for(int i1 = 0; i1 < speedItems.length; i1++) {
                    if(speedItems[i1].isSelected()) {
                        speedIndex = i1;
                        snake.setDefaultSpeed(speedDelay[i1]);
                        snake.resetSpeed();
                    }
                }
            });
        }
        speedItems[SPEED_DEFAULT_INDEX].setSelected(true);

        //设置头部图片（按素材本体颜色命名）
        String[] head = {Lang.t("Pink", "粉色"), Lang.t("Yellow", "黄色"), Lang.t("Peach", "桃色"), Lang.t("Green", "绿色"), Lang.t("Blue", "蓝色")};
        headItems = new JRadioButtonMenuItem[head.length];
        ButtonGroup headGroup = new ButtonGroup();
        ImageIcon[] headIcon = new ImageIcon[head.length];
        for(int i = 0; i < head.length; i++) {
            headIcon[i] = new ImageIcon("head//head" + i + ".png");
            headIcon[i].setImage(headIcon[i].getImage().getScaledInstance(16,16,Image.SCALE_SMOOTH));
        }
        for(int i = 0;i < head.length;i++) {
            headItems[i] = new JRadioButtonMenuItem(head[i]);
            headItems[i].setFont(f2);
            headItems[i].setIcon(headIcon[i]);
            set_head.add(headItems[i]);
            headGroup.add(headItems[i]);
            headItems[i].addActionListener(e -> {
                for(int i12 = 0; i12 < headItems.length; i12++) {
                    if(headItems[i12].isSelected() && snake != null) {
                        snake.setHeadIcon(i12);
                        bodyItems[i12].setSelected(true);//蛇身菜单同步到配套编号
                    }
                }
            });
        }
        headItems[0].setSelected(true);

        //设置身体图片
        String[] body = {Lang.t("Pink", "粉色"), Lang.t("Yellow", "黄色"), Lang.t("Peach", "桃色"), Lang.t("Green", "绿色"), Lang.t("Blue", "蓝色")};
        bodyItems = new JRadioButtonMenuItem[body.length];
        ButtonGroup bodyGroup = new ButtonGroup();
        ImageIcon[] bodyIcon = new ImageIcon[body.length];
        for(int i = 0; i < body.length; i++) {
            bodyIcon[i] = new ImageIcon("body//body" + i + ".png");
            bodyIcon[i].setImage(bodyIcon[i].getImage().getScaledInstance(16,16,Image.SCALE_SMOOTH));
        }
        for(int i = 0;i < body.length;i++) {
            bodyItems[i] = new JRadioButtonMenuItem(body[i]);
            bodyItems[i].setFont(f2);
            bodyItems[i].setIcon(bodyIcon[i]);
            set_body.add(bodyItems[i]);
            bodyGroup.add(bodyItems[i]);
            bodyItems[i].addActionListener(e -> {
                for(int i13 = 0; i13 < bodyItems.length; i13++) {
                    if(bodyItems[i13].isSelected()) snake.setBodyIcon(i13);
                }
            });
        }
        bodyItems[0].setSelected(true);


        about.addActionListener(e -> new About());
        help.addActionListener(e -> new Help());
    }

    public void initRightBar(){
        remove(label);remove(label2);remove(label3);remove(label4);
        remove(label6);remove(label7);remove(label8);
        remove(label9);remove(label10);
        remove(FoodCoor);remove(AILength);remove(Length);
        remove(Score);remove(Time);remove(Amount);remove(p);
        remove(Status);remove(Best);remove(Level);

        //布局
        int info_x = padding*3 + gameMap[0].length*pixel_per_unit;
        if(gameMode == 0){//player snake
            add(label);label.setBounds(info_x, 10, 80, 20);label.setFont(f);
            add(Length);Length.setBounds(info_x, 35, 80, 20);Length.setFont(f);
            add(label2);label2.setBounds(info_x, 70, 80, 20);label2.setFont(f);
            add(Time);Time.setBounds(info_x, 95, 80, 20);Time.setFont(f);
            add(label3);label3.setBounds(info_x, 130, 80, 20);label3.setFont(f);
            add(Score);Score.setBounds(info_x, 155, 80, 20);Score.setFont(f);
            add(label4);label4.setBounds(info_x, 190, 80, 20);label4.setFont(f);
            add(Amount);Amount.setBounds(info_x, 215, 80, 20);Amount.setFont(f);
        }else if(gameMode == 1){//ai snake
            add(label6);label6.setBounds(info_x, 10, 80, 20);label6.setFont(f);
            add(AILength);AILength.setBounds(info_x, 35, 80, 20);AILength.setFont(f);
            add(label2);label2.setBounds(info_x, 70, 80, 20);label2.setFont(f);
            add(Time);Time.setBounds(info_x, 95, 80, 20);Time.setFont(f);
            add(label7);label7.setBounds(info_x, 130, 80, 20);label7.setFont(f);
            add(FoodCoor);FoodCoor.setBounds(info_x, 155, 80, 20);FoodCoor.setFont(f);
            add(label8);label8.setBounds(info_x, 190, 80, 20);label8.setFont(f);
            add(Status);Status.setBounds(info_x, 215, 80, 20);Status.setFont(f);
        }else if(gameMode == 2){
            add(label);label.setBounds(info_x, 10, 80, 20);label.setFont(f);
            add(Length);Length.setBounds(info_x, 35, 80, 20);Length.setFont(f);
            add(label2);label2.setBounds(info_x, 70, 80, 20);label2.setFont(f);
            add(Time);Time.setBounds(info_x, 95, 80, 20);Time.setFont(f);
            add(label3);label3.setBounds(info_x, 130, 80, 20);label3.setFont(f);
            add(Score);Score.setBounds(info_x, 155, 80, 20);Score.setFont(f);
            add(label4);label4.setBounds(info_x, 190, 80, 20);label4.setFont(f);
            add(Amount);Amount.setBounds(info_x, 215, 80, 20);Amount.setFont(f);
            add(p);p.setBounds(info_x, 300, 70, 1);p.setBorder(BorderFactory.createLineBorder(Color.white));
            add(label6);label6.setBounds(info_x, 315, 80, 20);label6.setFont(f);
            add(AILength);AILength.setBounds(info_x, 340, 80, 20);AILength.setFont(f);
            add(label7);label7.setBounds(info_x, 365, 80, 20);label7.setFont(f);
            add(FoodCoor);FoodCoor.setBounds(info_x, 390, 80, 20);FoodCoor.setFont(f);
        }
        //最高分与难度：对抗模式挂在 AI 信息下方，单人/AI 模式填补子弹栏留下的空位
        int extra_y = (gameMode == 2) ? 430 : 250;
        add(label9);label9.setBounds(info_x, extra_y, 80, 20);label9.setFont(f);
        add(Best);Best.setBounds(info_x, extra_y + 25, 80, 20);Best.setFont(f);
        add(label10);label10.setBounds(info_x, extra_y + 60, 80, 20);label10.setFont(f);
        add(Level);Level.setBounds(info_x, extra_y + 85, 80, 20);Level.setFont(f);

        //初始化这些Label组成的Hashmap
        infos.put("FoodCoor", FoodCoor);            //食物坐标
        infos.put("AILength", AILength);            //AI长度
        infos.put("Length", Length);                //当前长度
        infos.put("Score", Score);                  //当前得分
        infos.put("Time", Time);                    //所花时间
        infos.put("Amount", Amount);                //食物个数
        infos.put("Status", Status);                //当前状态

        //字体颜色，为了便于分辨，设为白色
        label.setForeground(Color.white);
        label2.setForeground(Color.white);
        label3.setForeground(Color.white);
        label4.setForeground(Color.white);
        label6.setForeground(Color.white);
        label7.setForeground(Color.white);
        label8.setForeground(Color.white);
        FoodCoor.setForeground(Color.white);
        AILength.setForeground(Color.white);
        Length.setForeground(Color.white);
        Score.setForeground(Color.white);
        Time.setForeground(Color.white);
        Amount.setForeground(Color.white);
        Status.setForeground(Color.white);
        Best.setForeground(new Color(255, 226, 130));
        Level.setForeground(new Color(150, 220, 255));

        Best.setText("" + HighScore.get());
        Level.setText(difficultyName());
    }

    //当前难度名称（随语言切换）
    private String difficultyName(){
        if(difficulty == 0) return Lang.t("Casual", "休闲");
        if(difficulty == 2) return Lang.t("Hard", "困难");
        return Lang.t("Normal", "标准");
    }

    //当前难度下的炸弹出现概率
    public double getBombRate(){
        if(difficulty < 0) return BOMB_RATE[0];
        if(difficulty >= BOMB_RATE.length) return BOMB_RATE[BOMB_RATE.length - 1];
        return BOMB_RATE[difficulty];
    }

    //当前难度对场上保底食物数量的修正：休闲多吃一个，困难少吃一个
    public int getFoodBonus(){
        if(difficulty == 0) return 1;
        if(difficulty == 2) return -1;
        return 0;
    }

    //当前玩家得分（无玩家蛇时返回 0）
    public int getScore(){
        return snake == null ? 0 : snake.getPoint();
    }

    //新一局开始：清零本局统计并重新计时
    private void resetRoundStats(){
        eatenCount = 0;
        roundStartAt = System.currentTimeMillis();
        pausedTotal = 0L;
        pauseAt = 0L;
    }

    //暂停开关；只累计真实暂停时长，避免挂机把存活时间算进去
    private void markPause(boolean on){
        if(on){
            if(pauseAt == 0L) pauseAt = System.currentTimeMillis();
        } else if(pauseAt != 0L){
            pausedTotal += System.currentTimeMillis() - pauseAt;
            pauseAt = 0L;
        }
    }

    //本局有效存活时长（毫秒）：总耗时减去暂停时间
    private long livedMillis(){
        long end = pauseAt != 0L ? pauseAt : System.currentTimeMillis();
        return Math.max(0L, end - roundStartAt - pausedTotal);
    }

    //存活时长格式化成 mm:ss
    private String livedText(){
        long sec = livedMillis() / 1000L;
        return String.format("%02d:%02d", sec / 60, sec % 60);
    }

    //玩家蛇当前实际长度（蛇头 + 蛇身节数）
    private int snakeLength(){
        return snake == null ? 0 : snake.getBodyCoords().size();
    }

    //玩家蛇被淘汰：暂停游戏、标记死亡，并结算最高分
    public void onPlayerDie(){
        if(die) return;//已经结算过，避免同一帧被重复触发
        quit = true;
        markPause(true);//冻结计时，存活时长不含结算之后的等待时间
        pause = true;
        die = true;
        newRank = HighScore.submit(getScore());//结算历史榜，返回本局名次（未上榜为 -1）
        newRecord = newRank > 0;
        Best.setText("" + HighScore.get());
        repaint();

        //刷新纪录时弹出战绩卡（在 EDT 上创建，避免与绘制线程抢资源）
        if(newRecord){
            final int s = getScore(), e = eatenCount, l = snakeLength(), r = newRank;
            final String t = livedText();
            javax.swing.SwingUtilities.invokeLater(() -> showRecordCard(s, e, t, l, r));
        }
    }

    //弹出破纪录战绩卡；同一时刻只保留一张
    private void showRecordCard(int score, int eaten, String lived, int length, int rank){
        if(recordCardDialog != null){
            recordCardDialog.stopAnime();
            recordCardDialog.dispose();
        }
        recordCardDialog = new RecordCard(this, score, eaten, lived, length, rank,
                gameMode, chosenHead);
    }

    //关闭战绩卡（重新开局或换模式时调用）
    private void closeRecordCard(){
        if(recordCardDialog != null){
            recordCardDialog.stopAnime();
            recordCardDialog.dispose();
            recordCardDialog = null;
        }
    }

    //玩家蛇走完后，按真实坐标复核与 AI 蛇的碰撞：撞到 AI 蛇头算对撞，同归于尽；撞到 AI 蛇身则玩家淘汰
    public void checkPlayerHitAI(){
        if(snake == null || ai == null) return;
        if(quit || die || ai_die) return;

        Pos h = snake.getHead();
        if(h == null) return;

        Pos aiHead = ai.getHead();
        boolean hitHead = false, hitBody = false;
        for(Pos c : ai.getBodyCoords()){
            if(!c.equal(h)) continue;
            if(aiHead != null && c.equal(aiHead)) hitHead = true;
            else hitBody = true;
        }

        //互换位置判定：玩家走到 AI 上一步的蛇头格，且 AI 正好走到玩家的上一步蛇头格，属于对穿，双方同归于尽
        Pos myPrev = snake.getLastHead();
        Pos aiPrev = ai.getLastHead();
        if(!hitHead && !hitBody && myPrev != null && aiPrev != null && aiHead != null
                && h.equal(aiPrev) && aiHead.equal(myPrev)){
            hitHead = true;
        }

        if(hitHead){//头对头：双方同时淘汰
            new Music("music//over.wav").start();
            ai.goDie();
            onPlayerDie();
        }else if(hitBody){//撞到 AI 身体：玩家淘汰
            snake.die();
        }
    }

    //AI 蛇走完后，按真实坐标复核与玩家蛇的碰撞
    public void checkAIHitPlayer(){
        if(snake == null || ai == null) return;
        if(quit || die || ai_die) return;

        Pos h = ai.getHead();
        if(h == null) return;

        Pos pHead = snake.getHead();
        boolean hitHead = false, hitBody = false;
        for(Pos c : snake.getBodyCoords()){
            if(!c.equal(h)) continue;
            if(pHead != null && c.equal(pHead)) hitHead = true;
            else hitBody = true;
        }

        //互换位置判定：与玩家侧对称，防止两条蛇对穿而不判死
        Pos aiPrev = ai.getLastHead();
        Pos pPrev = snake.getLastHead();
        if(!hitHead && !hitBody && aiPrev != null && pPrev != null && pHead != null
                && h.equal(pPrev) && pHead.equal(aiPrev)){
            hitHead = true;
        }

        if(hitHead){//头对头：双方同时淘汰
            new Music("music//over.wav").start();
            onPlayerDie();
            ai.goDie();
        }else if(hitBody){//AI 撞到玩家身体：AI 淘汰
            new Music("music//over.wav").start();
            ai.goDie();
        }
    }

    public void initUI(){
        String lookAndFeel = UIManager.getSystemLookAndFeelClassName();
        try {
            UIManager.setLookAndFeel(lookAndFeel);
        } catch (ClassNotFoundException | InstantiationException | IllegalAccessException | UnsupportedLookAndFeelException e1) {
            e1.printStackTrace();
        }

        Image img = Toolkit.getDefaultToolkit().getImage("image//title.png");//窗口图标
        setIconImage(img);
        setTitle(Lang.t("Snake Game", "贪吃蛇游戏"));//游戏窗口标题（随语言变化）
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        int rows = gameMap.length, cols = gameMap[0].length;
        int gameW = cols*pixel_per_unit+pixel_rightBar;
        int gameH = rows * pixel_per_unit + 75;
        setSize(gameW, gameH);
        setResizable(false);
        setLayout(null);
        setLocationRelativeTo(null);

        //纯色背景
        background_label = new JLabel();
        background_label.setOpaque(true);
        background_label.setBackground(BG_COLORS[bgIndex]);
        background_label.setBounds(0,0, this.getWidth(), this.getHeight());
        this.getLayeredPane().add(background_label, Integer.valueOf(Integer.MIN_VALUE));

        JPanel imagePanel = (JPanel) this.getContentPane();
        imagePanel.setOpaque(false);

        paintPanel = new JPanel(){
            //绘制界面的函数
            public void paint(Graphics g1){
                super.paint(g1);
                Graphics2D g = (Graphics2D) g1;
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_NORMALIZE);

                //边框线
                if(show_padding){
                    g.setPaint(new GradientPaint(115,135,Color.CYAN,230,135,Color.MAGENTA,true));
                    g.setStroke( new BasicStroke(4,BasicStroke.CAP_BUTT,BasicStroke.JOIN_BEVEL));
                    g.drawRect(2, 2, padding*2-4+cols*pixel_per_unit, rows*pixel_per_unit+6);
                }

                //网格线
                if(show_grid) {
                    for(int i = 0; i <= cols; i++) {
                        g.setStroke( new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 3.5f, new float[] { 15, 10, }, 0f));//虚线
                        g.setColor(new Color(110, 116, 128));
                        g.drawLine(padding+i*pixel_per_unit,padding,padding+i*pixel_per_unit,padding+rows*pixel_per_unit);//画竖线
                    }

                    for(int i = 0;i <= rows; i++){
                        g.drawLine(padding,padding+i*pixel_per_unit,padding+cols*pixel_per_unit,padding+i*pixel_per_unit);//画横线
                    }
                }

                //暂停遮罩：半透明覆盖棋盘，并提示按空格继续
                if(pause && !die && !ai_die) {
                    int bx = padding, by = padding;
                    int bw = cols * pixel_per_unit, bh = rows * pixel_per_unit;
                    g.setColor(new Color(8, 12, 20, 145));
                    g.fillRect(bx, by, bw, bh);

                    g.setFont(new Font("微软雅黑", Font.BOLD, 36));
                    g.setColor(Color.white);
                    String p1 = Lang.t("Paused", "已暂停");
                    java.awt.FontMetrics pm = g.getFontMetrics();
                    g.drawString(p1, bx + bw / 2 - pm.stringWidth(p1) / 2, by + bh / 2 - 4);

                    g.setFont(new Font("微软雅黑", Font.PLAIN, 18));
                    g.setColor(new Color(205, 222, 240));
                    String p2 = Lang.t("Press Space to Resume", "按空格继续");
                    java.awt.FontMetrics pm2 = g.getFontMetrics();
                    g.drawString(p2, bx + bw / 2 - pm2.stringWidth(p2) / 2, by + bh / 2 + 34);
                }

                //显示淘汰信息：破纪录时画战绩卡，普通淘汰只给提示与历史前五
                if(die || ai_die) drawGameOverOverlay(g);

                drawScoreFxs(g);//最后画分数特效，保证盖在棋盘之上
            }
        };
        paintPanel.setOpaque(false);
        paintPanel.setBounds(0, 0, 1400, 1300);
        add(paintPanel);

        //鼠标连击监听：双击切换速度，三击切换背景
        MyMouseListener mouseListener = new MyMouseListener();
        paintPanel.addMouseListener(mouseListener);
        this.addMouseListener(mouseListener);

        initRightBar();
        initMenuBar();
    }

    public void resetLabel(){
        FoodCoor.setText("");
        AILength.setText("1");
        Length.setText("1");
        Score.setText("0");
        Time.setText("");
        Amount.setText("0");
        Status.setText(Lang.t("eating", "进食中"));
    }

    public void restart(){//重新开始游戏
        quit = true;
        closeRecordCard();//关掉上一局弹出的战绩卡
        resetLabel();
        speedIndex = difficulty;//新一局按所选难度决定起手速度档
        speedItems[speedIndex].setSelected(true);
        headItems[chosenHead].setSelected(true);
        bodyItems[0].setSelected(true);

        if(food != null) food.removeAll();//防御：极端情况下食物集可能尚未建立
        food = null;
        food = new Foodset(this);

        removeAllBrick();
        removeAllBoxes();

        loadGameMap(mapFile);//加载游戏地图

        initWalls();
        initBoxes();

        /*0表示只有player snake
         * 1表示只有ai snake
         * 2表示player snake 和 ai snake都存在
         * */
        if(gameMode == 0){
            snake.restart();
            snake = null;
            snake = new PlayerSnake(this);
        }else if(gameMode == 1){
            ai.restart();
            ai = null;
            ai = new AISnake(this);
        }else if(gameMode == 2){
            snake.restart();
            snake = null;
            snake = new PlayerSnake(this);
            ai.restart();
            ai = null;
            ai = new AISnake(this);
        }

        if(snake != null) {
            snake.setHeadIcon(chosenHead);
            snake.setDefaultSpeed(speedDelay[speedIndex]);//新蛇按当前速度档位初始化基础间隔
            snake.resetSpeed();
            bodyItems[chosenHead].setSelected(true);
        }

        if(timer != null) timer.reset();//防御：计时器只在 run() 中建立

        die = false;
        ai_die = false;
        quit = false;
        pause = false;
        newRecord = false;//新一局重置“新纪录”标记
        newRank = -1;
        resetRoundStats();//新一局重新计时
        Best.setText("" + HighScore.get());
        Level.setText(difficultyName());
        nextBgScore = SCORE_PER_BACKGROUND;//换背景的分数门槛按局重置
        updateInfos("Score", "0");//新的一局从 0 分开始

        System.out.println("\nGame restart...\t" + Util.getSysTime());
    }

    public void changeGameMode(int current_mode, int new_mode){
        quit = true;
        closeRecordCard();//换模式时同样关掉战绩卡
        resetLabel();
        speedIndex = difficulty;//切换模式后同样按难度决定起手速度
        speedItems[speedIndex].setSelected(true);
        headItems[chosenHead].setSelected(true);
        bodyItems[0].setSelected(true);

        if(food != null) food.removeAll();
        food = null;

        removeAllBrick();
        removeAllBoxes();

        loadGameMap(mapFile);//加载游戏地图

        initWalls();
        initBoxes();

        /*0表示只有player snake
         * 1表示只有ai snake
         * 2表示player snake 和 ai snake都存在
         * */
        if(current_mode == 0){
            snake.restart();
            snake = null;
        }else if(current_mode == 1){
            ai.restart();
            ai = null;
        }else if(current_mode == 2){
            snake.restart();
            snake = null;
            ai.restart();
            ai = null;
        }

        if(new_mode == 0){
            snake = new PlayerSnake(this);
        }else if(new_mode == 1){
            ai = new AISnake(this);
        }else if(new_mode == 2){
            snake = new PlayerSnake(this);
            ai = new AISnake(this);
        }

        if(snake != null) {
            snake.setHeadIcon(chosenHead);
            snake.setDefaultSpeed(speedDelay[speedIndex]);//新蛇按当前速度档位初始化基础间隔
            snake.resetSpeed();
            bodyItems[chosenHead].setSelected(true);
        }

        gameMode = new_mode;
        food = new Foodset(this);//按新模式重建食物（保底数量随模式与难度变化）
        initRightBar();

        timer.reset();

        die = false;
        ai_die = false;
        quit = false;
        pause = false;
        newRecord = false;
        newRank = -1;
        resetRoundStats();//换模式后同样重新计时
        Best.setText("" + HighScore.get());
        Level.setText(difficultyName());
        nextBgScore = SCORE_PER_BACKGROUND;//换背景的分数门槛按局重置
        updateInfos("Score", "0");//换模式后同样从 0 分开始

        System.out.println("\nGame restart...\t" + Util.getSysTime());
    }

    public Pos randomCoor(){
        int rows = gameMap.length, cols = gameMap[0].length;
        Random rand = new Random();

        //先随机找空位，最多重试若干次
        for(int t = 0; t < 100; t++){
            int x = rand.nextInt(rows);
            int y = rand.nextInt(cols);
            if(gameMap[x][y] == 0) return new Pos(x, y);
        }
        //随机没碰到空位就顺序扫描第一个空地
        for(int i = 0; i < rows; i++){
            for(int j = 0; j < cols; j++){
                if(gameMap[i][j] == 0) return new Pos(i, j);
            }
        }
        return new Pos(0, 0);
    }

    public void loadGameMap(String file) {
        FileInputStream fin = null;
        try {
            fin = new FileInputStream(file);
        } catch (FileNotFoundException e) {
            e.printStackTrace();
        }
        InputStreamReader reader = new InputStreamReader(fin);
        BufferedReader buffReader = new BufferedReader(reader);

        Vector<String> lines = new Vector<>();
        String line = "";
        while(true){
            try {
                if ((line = buffReader.readLine()) == null) break;
            } catch (IOException e) {
                e.printStackTrace();
            }
            lines.add(line);
        }

        try {
            buffReader.close();
        } catch (IOException e) {
            e.printStackTrace();
        }

        int rows = lines.size(), cols = lines.get(0).length()/2;
//        System.out.println("rows: " + rows + " cols: " + cols);

        gameMap = new int[rows][cols];
        for(int i = 0; i < rows; i++) {
            line = lines.get(i);
            for (int j = 0; j < cols; j++) {
                gameMap[i][j] = line.charAt(2*j)-'0';
            }
        }
    }

    public void initWalls(){
        int rows = gameMap.length, cols = gameMap[0].length;
        for(int i = 0; i < rows; i++){
            for(int j = 0; j < cols; j++){
                if(gameMap[i][j] == 3){
                    //加载砖块图片
                    ImageIcon brickIcon = new ImageIcon("image//brick.png");
                    brickIcon.setImage(brickIcon.getImage().getScaledInstance(28,28,Image.SCALE_SMOOTH));
                    JLabel label = new JLabel(brickIcon);
                    this.add(label);

                    Pos coor = new Pos(i, j);
                    //注意x是数组的行号，但是对应的是UI坐标系的y轴，所以这里要调换一下
                    label.setBounds(Util.getPixel(j, padding,pixel_per_unit), Util.getPixel(i, padding,pixel_per_unit), 28, 28);
                    walls.put(Util.coor_trans(new Pos(i, j), gameMap[0].length), label);
                }
            }
        }
    }

    public void removeBrick(Pos coor){
        JLabel label = walls.get(Util.coor_trans(coor, gameMap[0].length));
        if(label == null) return;//该格没有砖块（已被击碎或坐标失效），直接返回避免空指针
        label.setVisible(false);
        this.remove(label);
        walls.remove(Util.coor_trans(coor, gameMap[0].length));
    }

    public void removeAllBrick(){
        for(int key : walls.keySet()){
            JLabel label = walls.get(key);
            label.setVisible(false);
            this.remove(label);
        }

        walls.clear();
    }

    //初始化箱子：先布置地图文件里标记为5的箱子，没有则随机生成若干个
    private void initBoxes(){
        int rows = gameMap.length, cols = gameMap[0].length;
        for(int i = 0; i < rows; i++){
            for(int j = 0; j < cols; j++){
                if(gameMap[i][j] == 5){
                    addBox(new Pos(i, j));
                }
            }
        }
        if(boxes.isEmpty()){
            for(int k = 0; k < BOX_SPAWN_COUNT; k++){
                Pos c = randomBoxCoor();
                if(c != null) addBox(c);
            }
        }
    }

    private void addBox(Pos coor){
        JLabel lab = new JLabel();
        lab.setOpaque(true);
        lab.setBackground(new Color(150, 100, 50));
        lab.setBorder(BorderFactory.createLineBorder(new Color(90, 55, 20), 2));
        lab.setBounds(Util.getPixel(coor.y, padding, pixel_per_unit),
                Util.getPixel(coor.x, padding, pixel_per_unit), 28, 28);
        this.add(lab);
        boxes.put(Util.coor_trans(coor, gameMap[0].length), lab);
        setMap(coor.x, coor.y, 5);
    }

    private Pos randomBoxCoor(){
        int rows = gameMap.length, cols = gameMap[0].length;
        Random rand = new Random();
        for(int t = 0; t < 100; t++){
            int x = rand.nextInt(rows);
            int y = rand.nextInt(cols);
            //避开玩家蛇(0,0)和AI蛇(0,cols-1)的出生点
            if(gameMap[x][y] == 0 && !(x == 0 && y == 0) && !(x == 0 && y == cols - 1)){
                return new Pos(x, y);
            }
        }
        return null;
    }

    //把箱子从 from 推到 to：更新地图标记和标签位置
    public void pushBox(Pos from, Pos to){
        JLabel lab = boxes.remove(Util.coor_trans(from, gameMap[0].length));
        setMap(from.x, from.y, 0);
        if(lab != null){
            lab.setBounds(Util.getPixel(to.y, padding, pixel_per_unit),
                    Util.getPixel(to.x, padding, pixel_per_unit), 28, 28);
            boxes.put(Util.coor_trans(to, gameMap[0].length), lab);
        }
        setMap(to.x, to.y, 5);
    }

    public void removeAllBoxes(){
        for(JLabel lab : boxes.values()){
            lab.setVisible(false);
            this.remove(lab);
        }
        boxes.clear();
    }

    public void updateInfos(String key, String value){
        infos.get(key).setText(value);
    }

    //吃到食物时，在对应格子位置弹出 "+分数" 提示，并伴随闪烁的星星光点
    public void showFloatingText(Pos coor, String text){
        int px = Util.getPixel(coor.y, padding, pixel_per_unit) + 14;
        int py = Util.getPixel(coor.x, padding, pixel_per_unit) + 14;
        ScoreFx fx = new ScoreFx(text, px, py);
        scoreFxs.add(fx);//交给 paintPanel 统一绘制，保证永远在最上层
        paintPanel.repaint();
        if(scoreFxTimer == null){
            scoreFxTimer = new javax.swing.Timer(30, e -> {
                long now = System.currentTimeMillis();
                scoreFxs.removeIf(f -> now - f.start > SCORE_FX_DURATION);
                paintPanel.repaint();
                if(scoreFxs.isEmpty()) scoreFxTimer.stop();
            });
        }
        if(!scoreFxTimer.isRunning()) scoreFxTimer.start();
    }

    /** 单个分数特效的数据 */
    private static class ScoreFx {
        final String text;
        final int px, py;//棋盘坐标（像素）
        final long start = System.currentTimeMillis();
        final double[] angle = new double[9];//星星的初始角度
        final double[] dist = new double[9];//星星的扩散半径
        final double[] size = new double[9];//星星的大小系数

        ScoreFx(String text, int px, int py){
            this.text = text;
            this.px = px;
            this.py = py;
            Random r = new Random();
            for(int i = 0; i < angle.length; i++){
                angle[i] = i * Math.PI * 2 / angle.length + r.nextDouble() * 0.5;//匀开一圈，避免挤在一起
                dist[i] = 16 + r.nextDouble() * 24;
                size[i] = 0.75 + r.nextDouble() * 0.7;
            }
        }
    }

    //淘汰界面：压暗棋盘 + 提示；破纪录的详细战绩由弹出的战绩卡展示
    private void drawGameOverOverlay(Graphics2D g){
        int rows = gameMap.length, cols = gameMap[0].length;
        int bw = cols * pixel_per_unit, bh = rows * pixel_per_unit;
        int centerX = padding + bw / 2;
        int centerY = padding + bh / 2;

        g.setColor(new Color(8, 12, 22, 190));
        g.fillRect(padding, padding, bw, bh);

        Font msgFont = new Font("微软雅黑", Font.BOLD | Font.ITALIC, 28);
        g.setFont(msgFont);
        g.setColor(Color.white);

        String main = die ? Lang.t("You Died", "你被淘汰了") : Lang.t("AI Eliminated", "AI 已被淘汰");
        String sub = Lang.t("Press Esc to Restart", "按 Esc 重新开始");
        FontMetrics fm = g.getFontMetrics();
        g.drawString(main, centerX - fm.stringWidth(main) / 2, centerY - 12);
        g.drawString(sub, centerX - fm.stringWidth(sub) / 2, centerY + 24);

        java.util.List<Integer> topScores = HighScore.top();
        if(!topScores.isEmpty()){
            g.setFont(new Font("微软雅黑", Font.BOLD, 18));
            g.setColor(new Color(190, 208, 228));
            String ht = Lang.t("Top 5 Scores", "历史前五");
            FontMetrics fmh = g.getFontMetrics();
            int hy = centerY + 70;
            g.drawString(ht, centerX - fmh.stringWidth(ht) / 2, hy);

            g.setFont(new Font("微软雅黑", Font.PLAIN, 17));
            FontMetrics fmi = g.getFontMetrics();
            for(int i = 0; i < topScores.size(); i++){
                String row = (i + 1) + ".    " + topScores.get(i);
                g.setColor(i + 1 == newRank ? new Color(255, 226, 130) : new Color(218, 228, 240));
                g.drawString(row, centerX - fmi.stringWidth(row) / 2, hy + 28 + i * 24);
            }
        }
    }

    //把所有尚未结束的分数特效画到棋盘上
    private void drawScoreFxs(Graphics2D g){
        long now = System.currentTimeMillis();
        for(ScoreFx fx : scoreFxs){
            double p = Math.min(1.0, (now - fx.start) / (double) SCORE_FX_DURATION);
            float alpha = (float) (p < 0.55 ? 1.0 : 1.0 - (p - 0.55) / 0.45);//后半段淡出
            int cy = fx.py - (int) (p * 28);//整体上浮

            //星星：向外扩散 + 闪烁
            for(int i = 0; i < fx.angle.length; i++){
                double a = fx.angle[i] + p * 1.1;
                double d = fx.dist[i] * (0.6 + p * 0.8);
                int sx = fx.px + (int) (Math.cos(a) * d);
                int sy = cy + (int) (Math.sin(a) * d);
                int r = (int) ((9 - p * 3) * fx.size[i]);
                float twinkle = 0.45f + 0.55f * (float) Math.abs(Math.sin(p * 9 + i));
                drawStar(g, sx, sy, Math.max(3, r), alpha * twinkle);
            }

            //分数文字：金色字 + 深色描边 + 光晕
            g.setFont(Lang.font(Font.BOLD, 24));
            FontMetrics fm = g.getFontMetrics();
            int tw = fm.stringWidth(fx.text);
            int tx = fx.px - tw / 2;
            int ty = cy + 10;

            //文字背后的柔光
            float halo = 26f;
            g.setPaint(new RadialGradientPaint(new Point2D.Float(fx.px, cy), Math.max(halo, 1f),
                    new float[]{0f, 1f},
                    new Color[]{new Color(255, 226, 130, (int) (110 * alpha)), new Color(255, 226, 130, 0)}));
            g.fill(new Ellipse2D.Float(fx.px - halo, cy - halo, halo * 2, halo * 2));

            g.setColor(new Color(60, 38, 10, (int) (215 * alpha)));//描边
            for(int dx = -2; dx <= 2; dx++){
                for(int dy = -2; dy <= 2; dy++){
                    if(dx == 0 && dy == 0) continue;
                    g.drawString(fx.text, tx + dx, ty + dy);
                }
            }
            g.setColor(new Color(255, 236, 140, (int) (255 * alpha)));//金色主体
            g.drawString(fx.text, tx, ty);
        }
    }

    /** 画一颗带光晕的五角星 */
    private void drawStar(Graphics2D g, int cx, int cy, int r, float a){
        a = Math.max(0f, Math.min(1f, a));
        if(a <= 0.02f || r <= 0) return;

        float glow = r * 3.2f;
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), Math.max(glow, 1f),
                new float[]{0f, 0.45f, 1f},
                new Color[]{new Color(255, 252, 210, (int) (200 * a)), new Color(255, 240, 160, (int) (90 * a)), new Color(255, 240, 160, 0)}));
        g.fill(new Ellipse2D.Float(cx - glow, cy - glow, glow * 2, glow * 2));

        Path2D.Double star = new Path2D.Double();
        for(int i = 0; i < 10; i++){
            double rad = (i % 2 == 0) ? r : r * 0.45;
            double ang = -Math.PI / 2 + i * Math.PI / 5;
            double x = cx + Math.cos(ang) * rad;
            double y = cy + Math.sin(ang) * rad;
            if(i == 0) star.moveTo(x, y); else star.lineTo(x, y);
        }
        star.closePath();
        g.setColor(new Color(255, 253, 225, (int) (240 * a)));
        g.fill(star);
    }

    public Vector<Pos> getAllFoodCoor(){
        return food.getAllFoodCoors();
    }

    public void removeFood(Pos coor){
        food.removeFoodCoor(coor);
    }

    public int getFoodPoint(Pos coor){
        return food.getFoodPoint(coor);
    }

    public void run(){
        food = new Foodset(this);
        if(gameMode == 0) snake = new PlayerSnake(this);
        else if(gameMode == 1) ai = new AISnake(this);
        else if(gameMode == 2) {
            snake = new PlayerSnake(this);
            ai = new AISnake(this);
        }

        if(snake != null) {
            snake.setHeadIcon(chosenHead);
            snake.setDefaultSpeed(speedDelay[speedIndex]);//新蛇按当前速度档位初始化基础间隔
            snake.resetSpeed();
            headItems[chosenHead].setSelected(true);
            bodyItems[chosenHead].setSelected(true);
        }

        setFocusable(true);
        pause = false;//先解除初始暂停，避免首帧画出暂停遮罩
        resetRoundStats();//开局计时与食物计数清零
        Best.setText("" + HighScore.get());
        Level.setText(difficultyName());
        setVisible(true);
        timer = new Timer();

        //切换背景音乐：先停掉开始界面音乐（选模式、选角色期间一直沿用），再播放游戏内音乐
        Bgm menu = StartScreen.getMenuBgm();
        if(menu != null) menu.stopBgm();
        if(bgm == null) {
            bgm = new Bgm(pickGameBgm());
            bgm.start();
        }
    }

    //游戏内背景音乐：优先使用 music 目录下名字带 stardew / summer / hops / 啤酒花 的 wav（星露谷啤酒花小曲），
    //找不到才退回已清理过的原音轨
    private String pickGameBgm(){
        String[] candidates = {
                "music//bgm_stardew.wav",
                "music//stardew_hops.wav"
        };
        for(String path : candidates){
            if(new File(path).exists()) return path;
        }

        File dir = new File("music");
        File[] files = dir.listFiles();
        if(files != null){
            for(File f : files){
                String n = f.getName().toLowerCase();
                if(n.endsWith(".wav") && (n.contains("stardew") || n.contains("summer")
                        || n.contains("hops") || n.contains("啤酒花"))){
                    return "music//" + f.getName();
                }
            }
        }
        return "music//bgm_clean.wav";
    }

    //主函数入口
    public static void main(String[] args) {
        System.out.println("Application starting...\t" + Util.getSysTime());

        //先显示开始界面：选择语言(默认英文)、点击 Game Start 后才进入游戏
        StartScreen start = new StartScreen();
        start.setVisible(true);//模态，阻塞到用户点击开始
        if(!start.isStarted()) return;

        Scene game = new Scene();
        game.mapFile = "map//nowalls.txt";
        game.gameMode = 0;
        game.loadGameMap(game.mapFile);//加载游戏地图

        game.initUI();//初始化游戏界面
        game.showModeSelectDialog();//再选择单人/对抗
        game.showHeadSelectDialog();//最后选择角色
        game.showDifficultyDialog();//选择难度
        game.run();//开始游戏
        System.out.println("\nGame start...\t" + Util.getSysTime());
    }

    /*
     * 计时器类,负责计时
     * 调用方法，直接new一个此类，然后主界面就开始显示计时
     * new Timer();
     */
    private class Timer{
        private int hour = 0;
        private int min = 0;
        private int sec = 0;

        public Timer(){
            this.run();
        }

        public void run() {
            ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
            executor.scheduleAtFixedRate(() -> {
                if (!quit && !pause) {
                    sec +=1 ;
                    if(sec >= 60){
                        sec = 0;
                        min +=1 ;
                    }
                    if(min>=60){
                        min=0;
                        hour+=1;
                    }
                    if(food != null) food.ensureMinimum();//定时兜底：食物不足自动补齐
                    showTime();
                }
            }, 0, 1000, TimeUnit.MILLISECONDS);
        }

        public void reset() {
            hour = 0;
            min = 0;
            sec = 0;
        }

        private void showTime(){
            String strTime;
            if(hour < 10) strTime = "0"+hour+":";
            else strTime = ""+hour+":";

            if(min < 10) strTime = strTime+"0"+min+":";
            else strTime =strTime+ ""+min+":";

            if(sec < 10) strTime = strTime+"0"+sec;
            else strTime = strTime+""+sec;

            //在窗体上设置显示时间
            Time.setText(strTime);
        }
    }

    //左键双击：按顺序循环切换速度档位（龟速→行走→奔跑→疯狂→龟速…）
    private void switchSpeed() {
        if (snake == null) return;  //仅AI模式下没有玩家蛇，不切换速度
        speedIndex = (speedIndex + 1) % speedDelay.length;
        snake.setDefaultSpeed(speedDelay[speedIndex]);
        snake.resetSpeed();
        speedItems[speedIndex].setSelected(true);
    }

    //每吃到一个普通食物调用一次；累计满5个自动切换一次背景
    public void onFoodEaten(int score) {
        eatenCount++;//本局食物计数，用于破纪录卡片的战绩统计
        //分数跨过 50 的整数倍就换一套背景（一次吃 20 分也不会漏掉）
        while(score >= nextBgScore) {
            nextBgScore += SCORE_PER_BACKGROUND;
            switchBackground();
        }
    }

    //轮换到下一套纯色背景
    private void switchBackground() {
        bgIndex = (bgIndex + 1) % BG_COLORS.length;
        background_label.setBackground(BG_COLORS[bgIndex]);
    }

    //开局选择模式：0=单人(仅玩家蛇)，2=对抗(玩家蛇+AI蛇)，弹窗沿用开始界面的木框风格
    private void showModeSelectDialog() {
        JDialog dialog = new JDialog(this, Lang.t("Select Mode", "选择模式"), true);
        dialog.setSize(460, 300);
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(this);

        JPanel panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g1) {
                Graphics2D g = (Graphics2D) g1;
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setPaint(new GradientPaint(0, 0, new Color(0xCF, 0xEC, 0xFF), 0, getHeight(), new Color(0xEC, 0xF9, 0xFF)));
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        panel.setLayout(null);

        JLabel title = new JLabel(Lang.t("Choose Mode", "选择游戏模式"), SwingConstants.CENTER);
        title.setFont(Lang.font(Font.BOLD, 22));
        title.setForeground(new Color(0x6B, 0x41, 0x18));
        title.setBounds(0, 25, 445, 30);
        panel.add(title);

        GameButton solo = new GameButton(Lang.t("Solo (Player Only)", "单人（仅玩家）"));
        solo.setBounds(80, 90, 285, 52);
        solo.addActionListener(e -> { gameMode = 0; dialog.dispose(); });

        GameButton battle = new GameButton(Lang.t("Battle (Player vs AI)", "对抗（玩家 vs AI）"));
        battle.setBounds(80, 160, 285, 52);
        battle.addActionListener(e -> { gameMode = 2; dialog.dispose(); });

        panel.add(solo);
        panel.add(battle);
        dialog.add(panel);
        dialog.setVisible(true);
    }

    //开局先弹出蛇头选择框，选定后再进入游戏；按钮同样使用木框风格
    private void showHeadSelectDialog() {
        String[] headNames = {Lang.t("Pink", "粉色"), Lang.t("Yellow", "黄色"), Lang.t("Peach", "桃色"), Lang.t("Green", "绿色"), Lang.t("Blue", "蓝色")};
        JDialog dialog = new JDialog(this, Lang.t("Select Head", "选择角色"), true);
        dialog.setSize(680, 320);
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(this);

        JPanel panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g1) {
                Graphics2D g = (Graphics2D) g1;
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setPaint(new GradientPaint(0, 0, new Color(0xCF, 0xEC, 0xFF), 0, getHeight(), new Color(0xEC, 0xF9, 0xFF)));
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        panel.setLayout(null);

        JLabel title = new JLabel(Lang.t("Choose Your Character", "选择你的角色"), SwingConstants.CENTER);
        title.setFont(Lang.font(Font.BOLD, 22));
        title.setForeground(new Color(0x6B, 0x41, 0x18));
        title.setBounds(0, 20, 665, 30);
        panel.add(title);

        ImageIcon[] icons = new ImageIcon[5];
        for (int i = 0; i < 5; i++) {
            icons[i] = new ImageIcon("head//head" + i + ".png");
            icons[i].setImage(icons[i].getImage().getScaledInstance(84, 84, Image.SCALE_SMOOTH));
        }

        for (int i = 0; i < 5; i++) {
            JLabel icon = new JLabel(icons[i]);
            icon.setBounds(30 + i * 128, 70, 84, 84);
            panel.add(icon);

            GameButton button = new GameButton(headNames[i]);
            button.setFont(Lang.font(Font.BOLD, 15));
            button.setBounds(22 + i * 128, 172, 100, 44);
            final int tag = i;
            button.addActionListener(e -> {
                chosenHead = tag;
                dialog.dispose();
            });
            panel.add(button);
        }

        dialog.add(panel);
        dialog.setVisible(true);
    }

    //开局选择难度：休闲/标准/困难，分别对应起手速度、炸弹概率与场上食物量
    private void showDifficultyDialog() {
        JDialog dialog = new JDialog(this, Lang.t("Select Level", "选择难度"), true);
        dialog.setSize(460, 360);
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(this);

        JPanel panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g1) {
                Graphics2D g = (Graphics2D) g1;
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setPaint(new GradientPaint(0, 0, new Color(0xCF, 0xEC, 0xFF), 0, getHeight(), new Color(0xEC, 0xF9, 0xFF)));
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        panel.setLayout(null);

        JLabel title = new JLabel(Lang.t("Choose Level", "选择难度"), SwingConstants.CENTER);
        title.setFont(Lang.font(Font.BOLD, 22));
        title.setForeground(new Color(0x6B, 0x41, 0x18));
        title.setBounds(0, 22, 445, 30);
        panel.add(title);

        String[][] info = {
                {Lang.t("Casual", "休闲"), Lang.t("Slow start, fewer bombs", "起手慢，炸弹少")},
                {Lang.t("Normal", "标准"), Lang.t("Balanced speed and bombs", "速度与炸弹均衡")},
                {Lang.t("Hard", "困难"), Lang.t("Fast start, more bombs", "起手快，炸弹多")}
        };

        for (int i = 0; i < 3; i++) {
            GameButton b = new GameButton(info[i][0]);
            b.setBounds(70, 70 + i * 66, 300, 46);
            final int tag = i;
            b.addActionListener(e -> {
                difficulty = tag;
                speedIndex = tag;
                dialog.dispose();
            });
            panel.add(b);

            JLabel hint = new JLabel(info[i][1], SwingConstants.CENTER);
            hint.setFont(Lang.font(Font.PLAIN, 13));
            hint.setForeground(new Color(0x7A, 0x6A, 0x5A));
            hint.setBounds(70, 116 + i * 66, 300, 18);
            panel.add(hint);
        }

        dialog.add(panel);
        dialog.setVisible(true);
    }

    //查看历史前五战绩：随时可从菜单打开
    private void showHistoryDialog() {
        JDialog dialog = new JDialog(this, Lang.t("Score History", "历史记录"), true);
        dialog.setSize(430, 430);
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(this);

        JPanel panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g1) {
                Graphics2D g = (Graphics2D) g1;
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setPaint(new GradientPaint(0, 0, new Color(0xCF, 0xEC, 0xFF), 0, getHeight(), new Color(0xEC, 0xF9, 0xFF)));
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        panel.setLayout(null);

        JLabel title = new JLabel(Lang.t("Top 5 Scores", "历史前五战绩"), SwingConstants.CENTER);
        title.setFont(Lang.font(Font.BOLD, 22));
        title.setForeground(new Color(0x6B, 0x41, 0x18));
        title.setBounds(0, 20, 415, 30);
        panel.add(title);

        java.util.List<Integer> top = HighScore.top();
        if (top.isEmpty()) {
            JLabel empty = new JLabel(Lang.t("No records yet", "还没有记录，先玩一局吧"), SwingConstants.CENTER);
            empty.setFont(Lang.font(Font.PLAIN, 15));
            empty.setForeground(new Color(0x7A, 0x6A, 0x5A));
            empty.setBounds(0, 110, 415, 24);
            panel.add(empty);
        } else {
            for (int i = 0; i < top.size(); i++) {
                JLabel row = new JLabel((i + 1) + "        " + top.get(i), SwingConstants.CENTER);
                row.setFont(Lang.font(Font.BOLD, i == 0 ? 20 : 18));
                row.setForeground(i == 0 ? new Color(0xC8, 0x8A, 0x00) : new Color(0x4A, 0x4A, 0x5A));
                row.setBounds(0, 66 + i * 34, 415, 28);
                panel.add(row);
            }
        }

        GameButton close = new GameButton(Lang.t("Close", "关闭"));
        close.setBounds(120, 330, 180, 48);
        close.addActionListener(e -> dialog.dispose());
        panel.add(close);

        dialog.add(panel);
        dialog.setVisible(true);
    }

    //鼠标连击监听：左键双击切换速度，右键双击切换背景；用短计时器等后续点击，避免连击时误触发
    private class MyMouseListener extends MouseAdapter {
        @Override
        public void mouseClicked(MouseEvent e) {
            int button = e.getButton();
            clickCount = e.getClickCount();
            if (clickTimer != null) clickTimer.stop();
            clickTimer = new javax.swing.Timer(300, ev -> {
                if (button == MouseEvent.BUTTON3) {
                    //右键双击：切换背景
                    if (clickCount == 2) switchBackground();
                } else if (button == MouseEvent.BUTTON1) {
                    //左键双击：切换速度
                    if (clickCount == 2) switchSpeed();
                }
                clickCount = 0;
            });
            clickTimer.setRepeats(false);
            clickTimer.start();
        }
    }

    private class MyKeyListener implements KeyListener{
        @Override
        public void keyPressed(KeyEvent e) {
            int key = e.getKeyCode();
            Direction direction = null;
            if(gameMode != 1 && snake != null) direction = snake.getLastMove();

            if(key == KeyEvent.VK_RIGHT || key == KeyEvent.VK_D) {          //向右
                if(!quit && snake != null && direction != Direction.LEFT && gameMode != 1) {
                    snake.setDirection(Direction.RIGHT);
                }
            } else if(key == KeyEvent.VK_LEFT || key == KeyEvent.VK_A) {    //向左
                if(!quit && snake != null && direction != Direction.RIGHT && gameMode != 1) {
                    snake.setDirection(Direction.LEFT);
                }
            } else if(key == KeyEvent.VK_UP || key == KeyEvent.VK_W) {      //向上
                if(!quit && snake != null && direction != Direction.DOWN && gameMode != 1) {
                    snake.setDirection(Direction.UP);
                }
            } else if(key == KeyEvent.VK_DOWN || key == KeyEvent.VK_S) {    //向下
                if(!quit && snake != null && direction != Direction.UP && gameMode != 1) {
                    snake.setDirection(Direction.DOWN);
                }
            } else if(key == KeyEvent.VK_ESCAPE) {  //重新开始
                restart();
            } else if(key == KeyEvent.VK_SPACE) {
                if(die || ai_die) return;//已淘汰时只能按 Esc 重开，忽略暂停切换
                if(!pause) {//暂停
                    pause = true;
                    markPause(true);//暂停期间不计入存活时长
                    System.out.println("暂停...");
                } else {//开始
                    pause = false;
                    markPause(false);//恢复计时
                    System.out.println("开始...");
                }
                paintPanel.repaint();//立即刷新暂停遮罩
            }
        }

        @Override
        public void keyReleased(KeyEvent e) {
            // TODO Auto-generated method stub
        }

        @Override
        public void keyTyped(KeyEvent e) {
            // TODO Auto-generated method stub
        }
    }

}
