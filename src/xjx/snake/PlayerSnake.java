package xjx.snake;

import javax.swing.ImageIcon;
import javax.swing.JLabel;
import java.util.LinkedList;
import java.util.HashMap;
import java.util.Map;
import java.awt.Image;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.Deque;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import xjx.game.*;

/**
 * 玩家控制的蛇。
 * 响应方向键移动、进食加分与逐级加速、推动箱子、发射子弹，并负责自身撞墙/出界/撞身/撞 AI/吃炸弹的死亡判定。
 */
public class PlayerSnake {
    private Scene GameUI;//母窗体,即游戏主界面
    private Direction direction = Direction.RIGHT;//蛇当前前进的方向,初始化默认向右移动
    private volatile int speed = 500;//当前刷新间隔(ms)，越小蛇走得越快
    private int defaultSpeed = 500;//速度档位对应的基础间隔(ms)
    private int foodEaten = 0;//已吃到的食物数量，用于累计加速
    private static final int FOODS_PER_SPEED_LEVEL = 5;//每吃满5个豆提升一档速度
    private static final int SPEED_UP_PER_LEVEL = 20;//每档速度刷新间隔缩短的毫秒数
    private static final int MIN_SPEED = 70;//刷新间隔下限(ms)，即最高速度
    private Deque<Body> body = new LinkedList<>();//用于描述蛇身体节点的数组，保存蛇身体各个节点的坐标
    private int point = 0;//当前蛇得了多少分
    private int bulletNumber = 5;//蛇的子弹数目
    private volatile boolean pushing = false;//上一步是否在推箱子（推箱子时走得慢一些）
    private static final double PUSH_SLOW_RATIO = 1.6;//推箱子时的刷新间隔倍数，越大越慢

    private ImageIcon[] headIcon = new ImageIcon[5];//表示蛇头的五张图片
    private int headIconTag = 0;//头部默认加载第0张图片
    private ImageIcon[] bodyIcon = new ImageIcon[5];//表示蛇身的五张图片
    private int bodyIconTag = 0;//身体默认加载第0张图片

    private final Map<String, ImageIcon> headCache = new HashMap<>();//按"头编号+方向"缓存旋转后的蛇头

    private ScheduledExecutorService executor;//刷新线程

    /** 构造玩家蛇：加载头/身皮肤素材，在地图 (0,0) 放置蛇头并启动移动刷新线程 */
    public PlayerSnake(Scene GameUI){
        this.GameUI = GameUI;

        //加载5张蛇头和5张蛇身体图片
        for(int i = 0;i < 5;i++) {
            headIcon[i] = new ImageIcon("head//head" + i + ".png");
            headIcon[i].setImage(headIcon[i].getImage().getScaledInstance(28,28,Image.SCALE_SMOOTH));//保持图片的清晰

            bodyIcon[i] = new ImageIcon("body//body" + i + ".png");
            bodyIcon[i].setImage(bodyIcon[i].getImage().getScaledInstance(28,28,Image.SCALE_SMOOTH));//保持图片的清晰
        }

        Body head = new Body(0,0,headIcon[headIconTag]);//初始化头部在(0,0)位置
        body.addFirst(head);
        GameUI.add(head.label);
        head.label.setBounds(Util.getPixel(head.coor.y, GameUI.padding, GameUI.pixel_per_unit),
                Util.getPixel(head.coor.x, GameUI.padding, GameUI.pixel_per_unit), 28, 28);
        GameUI.setMap(0, 0, 1);

        run();
    }

    /** 判断目标坐标是否会导致死亡：出界、撞砖墙、撞自己身体、撞 AI 蛇身 */
    public boolean checkDeath(Pos coor){
        int[][] map = GameUI.getMap();
        int rows = map.length, cols = map[0].length;
        int x = coor.x, y = coor.y;
        /*
        * 死亡条件：
        * 1. 跑出游戏界面
        * 2. 碰到障碍物
        * 3. 碰到自己
        * 4. 碰到AI
        * */
        return x < 0 || x >= rows || y < 0 || y >= cols || map[x][y] == 1 || map[x][y] == 3 || map[x][y] == 4;
    }

    /** 检查目标坐标是否吃到食物：普通食物加分并加速；子弹增加弹药；炸弹直接淘汰玩家蛇 */
    public boolean checkEat(Pos coor){
        int _point = GameUI.getFoodPoint(coor);
        if(_point == -1){//没吃到食物
            return false;
        } else if(_point == -2){//吃到炸弹，炸弹爆炸音效 + 直接死亡
            new Music("music//explode.wav").start();
            new Music("music//over.wav").start();
            GameUI.quit = true;
            GameUI.pause = true;
            GameUI.die = true;
            GameUI.repaint();
            return true;
        } else {//吃到了食物
            new Music("music//eat.wav").start();
            point += _point;
            speedUp();//吃到的食物越多，蛇越快
            GameUI.onFoodEaten(point);//累计分数，每满 50 分自动换背景
            //弹出这次吃到的实际分数（普通食物 +10，汉堡/薯条/鸡块 +20），子弹则提示弹药
            String tip = (_point == 0)
                    ? Lang.t("+1 Ammo", "+1 子弹")
                    : "+" + _point;
            if(_point == 0) {//食物是子弹
                bulletNumber ++;
                GameUI.updateInfos("Weapon", "" + bulletNumber);
            }

            GameUI.showFloatingText(coor, tip);//弹出 "+分数" 与星星特效
            GameUI.removeFood(new Pos(coor.x, coor.y));
            //刷新界面信息
            GameUI.updateInfos("Score", "" + point);
            GameUI.updateInfos("Length", "" + body.size());
            GameUI.updateInfos("Amount", "" + GameUI.getAllFoodCoor().size());
            GameUI.setMap(coor.x, coor.y, 1);
            return true;
        }
    }

    /** 设置蛇当前前进方向 */
    public void setDirection(Direction direction){
        this.direction = direction;
    }

    /** 获取蛇当前前进方向 */
    public Direction getDirection(){
        return direction;
    }

    /** 按当前累计进食档位重置实际刷新间隔 */
    public void resetSpeed(){
        applySpeed();
    }

    //按“基础间隔 - 已提升档数×每档加速量”计算当前间隔，并保证不低于下限；每满5个豆提升一档
    private void applySpeed(){
        int level = foodEaten / FOODS_PER_SPEED_LEVEL;
        int s = defaultSpeed - level * SPEED_UP_PER_LEVEL;
        if(s < MIN_SPEED) s = MIN_SPEED;
        speed = s;
    }

    //吃到食物后调用：吃的越多，刷新间隔越短，蛇越快
    private void speedUp(){
        foodEaten++;
        applySpeed();
    }

    /** 设置速度档位对应的基础刷新间隔(ms) */
    public void setDefaultSpeed(int speed){
        this.defaultSpeed = speed;
    }

    /** 获取当前实际刷新间隔(ms)，间隔越小速度越快 */
    public int getSpeed(){
        return speed;
    }

    /** 获取已吃到的食物数量 */
    public int getFoodEaten(){
        return foodEaten;
    }

    /** 切换蛇头皮肤编号，并同步配套蛇身编号 */
    public void setHeadIcon(int tag){
        headIconTag = tag;
        bodyIconTag = tag;//蛇身与蛇头使用同编号配套素材
        show();
        GameUI.repaint();
    }

    //根据当前移动方向，把朝右的蛇头素材旋转/翻转到对应朝向
    private ImageIcon getDirectionalHeadIcon() {
        String key = headIconTag + "_" + direction;
        if (headCache.containsKey(key)) return headCache.get(key);

        ImageIcon base = headIcon[headIconTag];
        Image img = base.getImage();
        int w = img.getWidth(null), h = img.getHeight(null);
        BufferedImage bi = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = bi.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);

        AffineTransform t = new AffineTransform();
        switch (direction) {
            case LEFT:   //水平镜像朝左
                t.scale(-1, 1);
                t.translate(-w, 0);
                break;
            case UP:     //逆时针90°朝上
                t.rotate(-Math.PI / 2, w / 2.0, h / 2.0);
                break;
            case DOWN:   //顺时针90°朝下
                t.rotate(Math.PI / 2, w / 2.0, h / 2.0);
                break;
            default:     //RIGHT 保持朝右
                break;
        }
        g.drawImage(img, t, null);
        g.dispose();

        ImageIcon icon = new ImageIcon(bi);
        headCache.put(key, icon);
        return icon;
    }

    /** 切换蛇身皮肤编号 */
    public void setBodyIcon(int tag){
        bodyIconTag = tag;
        show();
        GameUI.repaint();
    }

    /** 从主界面移除全部蛇身节点（隐藏并卸载对应控件） */
    public void removeAll(){
        for (Body node : body) {
            node.label.setVisible(false);
            GameUI.remove(node.label);
        }
    }

    /** 沿指定方向查找最近的砖墙坐标，作为子弹命中目标；若该方向无墙则返回 (0,0) */
    public Pos searchTarget(Pos coor, Direction d){
        int row = coor.x, col = coor.y;
        int[][] gameMap = GameUI.getMap();
        int rows = gameMap.length, cols = gameMap[0].length;
        switch (d){
            case UP:
            {
                for(int i = row; i >= 0; i--){
                    if(gameMap[i][col] == 3){
                        return new Pos(i, col);
                    }
                }
            }
            case DOWN:
            {
                for(int i = row; i < rows; i++){
                    if(gameMap[i][col] == 3){
                        return new Pos(i, col);
                    }
                }
            }
            case LEFT:{
                for(int j = col; j >= 0; j--){
                    if(gameMap[row][j] == 3){
                        return new Pos(row, j);
                    }
                }
            }
            case RIGHT:{
                for(int j = col; j < cols; j++){
                    if(gameMap[row][j] == 3){
                        return new Pos(row, j);
                    }
                }
            }
        }

        return new Pos(0, 0);
    }

    /** 发射一枚子弹：前方有砖墙且有剩余弹药时，朝当前方向生成一枚火焰并扣减弹药数；否则不发射 */
    public void fire(){
        if(bulletNumber > 0){
            Direction d = getDirection();
            Pos coor = body.getFirst().coor;
            Pos target = searchTarget(coor, d);//找到火焰的目标
            int[][] m = GameUI.getMap();
            boolean hasWall = target.x >= 0 && target.x < m.length && target.y >= 0 && target.y < m[0].length
                    && m[target.x][target.y] == 3;//只有目标格确实是砖墙才发射

            if(!hasWall) return;

            System.out.println("Fire a bullet, target:" + target.x + "," +target.y);
            new Fire(this.GameUI, coor, target, d);

            bulletNumber--;
            GameUI.updateInfos("Weapon", "" + bulletNumber);//刷新界面上显示的子弹数目
        }
    }

    /** 重新开始：先移除界面上的蛇节点，再关停移动线程 */
    public void restart(){
        removeAll();
        quit();
    }

    /** 关停移动刷新线程 */
    public void quit(){
        executor.shutdownNow();//退出线程
    }

    /** 按身体节点坐标重新布局蛇头/蛇身图片，蛇头按当前方向旋转 */
    public void show(){
        for (Body node : body) {
            node.label.setBounds(Util.getPixel(node.coor.y, GameUI.padding, GameUI.pixel_per_unit),
                    Util.getPixel(node.coor.x, GameUI.padding, GameUI.pixel_per_unit), 28, 28);
            node.label.setIcon(bodyIcon[bodyIconTag]);
        }
        Body node = body.getFirst();
        node.label.setIcon(getDirectionalHeadIcon());
    }

    /** 单步移动：计算下一步坐标，先处理推箱子，再判定死亡；未吃到食物则去尾，吃到食物则保留尾节增长 */
    public void move(){
        pushing = false;//每步先复位，只有真的推动了箱子才会置为 true
        Pos head,next_coor = new Pos(0,0);
        if(direction == Direction.UP){
            head = body.getFirst().coor;//获取头部
            next_coor = new Pos(head.x-1, head.y);//头部向上移动一个单位后的坐标
        } else if(direction == Direction.DOWN){
            head = body.getFirst().coor;//获取头部
            next_coor = new Pos(head.x+1, head.y);//头部向下移动一个单位后的坐标
        } else if(direction == Direction.LEFT){
            head = body.getFirst().coor;//获取头部
            next_coor = new Pos(head.x, head.y-1);//头部向左移动一个单位后的坐标
        } else if(direction == Direction.RIGHT){
            head = body.getFirst().coor;//获取头部
            next_coor = new Pos(head.x, head.y+1);//头部向右移动一个单位后的坐标
        }

        int dx = 0, dy = 0;
        switch(direction){
            case UP: dx = -1; break;
            case DOWN: dx = 1; break;
            case LEFT: dy = -1; break;
            case RIGHT: dy = 1; break;
        }

        int[][] map = GameUI.getMap();
        int rows = map.length, cols = map[0].length;
        boolean inBounds = next_coor.x >= 0 && next_coor.x < rows
                && next_coor.y >= 0 && next_coor.y < cols;
        if(inBounds && map[next_coor.x][next_coor.y] == 5){//前方是可推动的箱子
            Pos beyond = new Pos(next_coor.x + dx, next_coor.y + dy);
            if(beyond.x < 0 || beyond.x >= rows || beyond.y < 0 || beyond.y >= cols
                    || map[beyond.x][beyond.y] != 0){
                return;//箱子前方被堵，推不动，本步原地不动
            }
            GameUI.pushBox(next_coor, beyond);//把箱子推到前方空位
            pushing = true;//正在推箱子，这一步之后走得慢一些
        }

        if(checkDeath(next_coor)) {//判断下一步是否死亡（含出界、撞墙、撞自己、撞AI）
            new Music("music//over.wav").start();
            GameUI.quit = true;
            GameUI.pause = true;
            GameUI.die = true;
            GameUI.repaint();
        } else {
            Body next_node = new Body(next_coor, headIcon[headIconTag]);
            body.addFirst(next_node);//添头
            GameUI.setMap(next_coor.x, next_coor.y, 1);
            next_node.label.setVisible(true);
            GameUI.add(next_node.label);

            if(!checkEat(next_coor)) {//没吃到食物就去尾，否则不用去掉，因为添加的头刚好是吃到一个食物后增长的一节
                Body tail = body.pollLast();//去尾
                if (tail != null) {
                    GameUI.setMap(tail.coor.x, tail.coor.y, 0);
                    tail.label.setVisible(false);
                    GameUI.remove(tail.label);
                    //添头去尾实现移动
                }
            }else{
                GameUI.removeFood(new Pos(next_coor.x, next_coor.y));
            }
        }
    }

    /** 启动单线程定时刷新：按当前间隔循环移动并重绘；每轮重新读取 speed，加速后立即生效 */
    public void run(){
        applySpeed();
        final ScheduledExecutorService ex = Executors.newSingleThreadScheduledExecutor();
        executor = ex;
        //每轮循环都重新读取speed，所以吃食物加速后下一轮立刻生效，无需重建线程
        ex.submit(() -> {
            while(!ex.isShutdown()){
                long start = System.currentTimeMillis();
                if(!GameUI.pause && !GameUI.quit){
                    move();
                    show();
                }
                long cost = System.currentTimeMillis() - start;
                long interval = pushing ? Math.round(speed * PUSH_SLOW_RATIO) : speed;//推箱子这一步的节奏更慢
                long sleepTime = interval - cost;
                if(sleepTime < 5) sleepTime = 5;
                try{
                    Thread.sleep(sleepTime);
                }catch(InterruptedException e){
                    break;
                }
            }
        });
    }
}