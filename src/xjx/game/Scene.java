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
    private final JLabel label5 = new JLabel(Lang.t("Bullets:", "子弹："));
    private final JLabel label6 = new JLabel(Lang.t("AI Length:", "AI 长度："));
    private final JLabel label7 = new JLabel(Lang.t("Food Pos:", "食物坐标："));
    private final JLabel label8 = new JLabel(Lang.t("Status:", "状态："));
    private final JLabel FoodCoor = new JLabel("");
    private final JLabel AILength = new JLabel("1");
    private final JLabel Length = new JLabel("1");
    private final JLabel Score = new JLabel("0");
    private final JLabel Time = new JLabel("");
    private final JLabel Amount = new JLabel("0");
    private final JLabel Weapon = new JLabel("5");
    private final JLabel Status = new JLabel("eating");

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

    /** 查询指定坐标上食物的种类：-1=无食物，0~4=普通食物，5=子弹，6=炸弹 */
    public int getFoodKind(Pos p){
        return food == null ? -1 : food.getFoodKind(p);
    }

    /** 设置地图上指定格子的编码值 */
    public synchronized void setMap(int i, int j, int e){
        gameMap[i][j] = e;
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
        bar.add(Settings);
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
        remove(label5);remove(label6);remove(label7);
        remove(FoodCoor);remove(AILength);remove(Length);
        remove(Score);remove(Time);remove(Amount);remove(Weapon);remove(p);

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
            add(label5);label5.setBounds(info_x, 250, 80, 20);label5.setFont(f);
            add(Weapon);Weapon.setBounds(info_x, 275, 80, 20);Weapon.setFont(f);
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
            add(label5);label5.setBounds(info_x, 250, 80, 20);label5.setFont(f);
            add(Weapon);Weapon.setBounds(info_x, 275, 80, 20);Weapon.setFont(f);
            add(p);p.setBounds(info_x, 300, 70, 1);p.setBorder(BorderFactory.createLineBorder(Color.white));
            add(label6);label6.setBounds(info_x, 315, 80, 20);label6.setFont(f);
            add(AILength);AILength.setBounds(info_x, 340, 80, 20);AILength.setFont(f);
            add(label7);label7.setBounds(info_x, 365, 80, 20);label7.setFont(f);
            add(FoodCoor);FoodCoor.setBounds(info_x, 390, 80, 20);FoodCoor.setFont(f);
        }
        //初始化这些Label组成的Hashmap
        infos.put("FoodCoor", FoodCoor);            //食物坐标
        infos.put("AILength", AILength);            //AI长度
        infos.put("Length", Length);                //当前长度
        infos.put("Score", Score);                  //当前得分
        infos.put("Time", Time);                    //所花时间
        infos.put("Amount", Amount);                //食物个数
        infos.put("Weapon", Weapon);                //剩余子弹
        infos.put("Status", Status);                //当前状态

        //字体颜色，为了便于分辨，设为白色
        label.setForeground(Color.white);
        label2.setForeground(Color.white);
        label3.setForeground(Color.white);
        label4.setForeground(Color.white);
        label5.setForeground(Color.white);
        label6.setForeground(Color.white);
        label7.setForeground(Color.white);
        label8.setForeground(Color.white);
        FoodCoor.setForeground(Color.white);
        AILength.setForeground(Color.white);
        Length.setForeground(Color.white);
        Score.setForeground(Color.white);
        Time.setForeground(Color.white);
        Amount.setForeground(Color.white);
        Weapon.setForeground(Color.white);
        Status.setForeground(Color.white);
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

                //显示淘汰信息：按棋盘区域水平居中，避免长文案被右侧信息栏或窗口边缘裁切
                if(die || ai_die) {
                    Font msgFont = new Font("微软雅黑",Font.BOLD | Font.ITALIC,28);
                    g.setFont(msgFont);
                    g.setColor(Color.white);

                    int centerX = padding + cols*pixel_per_unit/2;//棋盘区域水平中心（不含右侧信息栏）
                    int centerY = padding + rows*pixel_per_unit/2;//棋盘区域垂直中心

                    String main = die ? Lang.t("You Died", "你被淘汰了") : Lang.t("AI Eliminated", "AI 已被淘汰");
                    String sub = Lang.t("Press Esc to Restart", "按 Esc 重新开始");
                    java.awt.FontMetrics fm = g.getFontMetrics();

                    int wMain = fm.stringWidth(main);
                    g.drawString(main, centerX - wMain/2, centerY - 12);
                    int wSub = fm.stringWidth(sub);
                    g.drawString(sub, centerX - wSub/2, centerY + 24);
                }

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
        Weapon.setText("5");
        Status.setText(Lang.t("eating", "进食中"));
    }

    public void restart(){//重新开始游戏
        quit = true;
        resetLabel();
        speedIndex = SPEED_DEFAULT_INDEX;//每局重开都回到统一的初始速度档，避免上一局提速残留
        speedItems[speedIndex].setSelected(true);
        headItems[chosenHead].setSelected(true);
        bodyItems[0].setSelected(true);

        food.removeAll();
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

        timer.reset();

        die = false;
        ai_die = false;
        quit = false;
        pause = false;
        nextBgScore = SCORE_PER_BACKGROUND;//换背景的分数门槛按局重置
        updateInfos("Score", "0");//新的一局从 0 分开始

        System.out.println("\nGame restart...\t" + Util.getSysTime());
    }

    public void changeGameMode(int current_mode, int new_mode){
        quit = true;
        resetLabel();
        speedIndex = SPEED_DEFAULT_INDEX;//切模式同样回到统一初始速度
        speedItems[speedIndex].setSelected(true);
        headItems[chosenHead].setSelected(true);
        bodyItems[0].setSelected(true);

        food.removeAll();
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
        initRightBar();

        timer.reset();

        die = false;
        ai_die = false;
        quit = false;
        pause = false;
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
        setVisible(true);
        timer = new Timer();
        pause = false;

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
            if(gameMode != 1 && snake != null) direction = snake.getDirection();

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
                if(!pause) {//暂停
                    pause = true;
                    System.out.println("暂停...");
                } else {//开始
                    pause = false;
                    System.out.println("开始...");
                }
            }

    		//发射子弹
            if (gameMode != 1 && snake != null && e.isShiftDown() && !pause) {//gameMode = 1表示界面上只有AI蛇
                snake.fire();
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
