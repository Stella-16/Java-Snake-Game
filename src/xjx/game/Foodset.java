package xjx.game;

import java.awt.Image;
import java.util.*;
import javax.swing.ImageIcon;
import javax.swing.JLabel;

/**
 * 食物集合：负责随机生成食物、按保底数量补齐、20 秒到期自动消失刷新，
 * 并提供食物种类/得分查询、坐标列表与界面控件的挂载卸载。
 */
public class Foodset {
    private Scene GameUI;//母窗体,即游戏主界面
    private List<Food> food = new LinkedList<>();//用于描述食物的数组
    private Vector<Pos> food_coors = new Vector<>();
    private Vector<JLabel> food_labels = new Vector<>();
    private static final int FOODKIND = 10;//0~4 普通食物 10分；5 子弹；6 炸弹；7 汉堡 / 8 薯条 / 9 鸡块 20分
    private int[] point = new int[]{10, 10, 10, 10, 10, 0, 0, 20, 20, 20};//10种食物各自对应的得分（6号为炸弹，无得分）
    private ImageIcon[] foodIcon = new ImageIcon[FOODKIND];//7种食物各自对应的图标（含炸弹）
    private int minFoods;//场上保底"可食用"食物数量（炸弹不计入）：对抗模式至少3个，单人模式至少4个
    private static final int MAX_FOODS = 8;//场上食物总数上限，避免铺满整屏
    private static final long LIFE_MS = 20000;//每个食物存活20秒，到期消失并刷新
    private javax.swing.Timer expireTimer;

    /** 构造食物集合：加载 7 种食物图标，按模式确定保底数量，生成初始食物并启动到期清扫计时器 */
    public Foodset(Scene GameUI){
        this.GameUI = GameUI;
        minFoods = GameUI.gameMode == 2 ? 3 : 4;
        //加载6张食物的图片
        for(int i = 0;i < FOODKIND;i++) {
            foodIcon[i] = new ImageIcon("food//food" + i + ".png");
            foodIcon[i].setImage(foodIcon[i].getImage().getScaledInstance(28,28,Image.SCALE_SMOOTH));//保持图片的清晰
        }

        produceFood();

        show();

        //每0.5秒检查一次，到期食物自动消失并补齐新的
        expireTimer = new javax.swing.Timer(500, e -> sweepExpired());
        expireTimer.start();
    }

    //生成一个随机食物并放到场上
    private Food spawnOne(){
        Random rand = new Random();
        Pos coor = GameUI.randomCoor();
        //随机到被占用格子时重试几次，避免叠到蛇身/箱子/食物上
        for(int t = 0; t < 20 && GameUI.getMap()[coor.x][coor.y] != 0; t++){
            coor = GameUI.randomCoor();
        }
        if(GameUI.getMap()[coor.x][coor.y] != 0) return null;

        double prob = rand.nextDouble();
        int foodtag;
        if(prob < 0.08)       foodtag = 6;//炸弹 8%
        else if(prob < 0.15)  foodtag = 5;//子弹 7%
        else if(prob < 0.24)  foodtag = 7;//汉堡 9%
        else if(prob < 0.33)  foodtag = 8;//薯条 9%
        else if(prob < 0.42)  foodtag = 9;//鸡块 9%
        else                  foodtag = rand.nextInt(5);//剩下的都是普通食物（各10分）

        GameUI.setMap(coor.x, coor.y, 2);
        Food newfood = new Food(foodtag, coor, foodIcon[foodtag]);
        newfood.expireAt = System.currentTimeMillis() + LIFE_MS;
        food.add(newfood);
        food_coors.add(coor);
        GameUI.add(newfood.label);
        food_labels.add(newfood.label);
        return newfood;
    }

    /** 批量生成初始食物：数量在保底值基础上浮动，并确保可食用食物数量达标 */
    public void produceFood(){
        Random rand = new Random();
        int amount = minFoods + rand.nextInt(2);//保底数量 + 0~1 个

        for(int i = 0; i < amount; i++) {
            if(food.size() >= MAX_FOODS) break;
            spawnOne();
        }
        ensureMinCount(minFoods);//炸弹不计数，最后统一补齐可食用食物

        GameUI.updateInfos("Amount", food.size() + "");//刷新GameUI界面上显示食物数量的Label
        show();
    }

    /** 统计场上可食用食物数量（炸弹 kind==6 不计入，吃到会死亡） */
    private int countEdible(){
        int n = 0;
        for(Food node : food){
            if(node.kind != 6) n++;
        }
        return n;
    }

    //保证场上"可食用"食物数量不少于 min，不足则补充（炸弹不计入，且总数不超过 MAX_FOODS）
    public synchronized void ensureMinCount(int min){
        int guard = 0;
        while(countEdible() < min && food.size() < MAX_FOODS && guard++ < 50) {
            if(spawnOne() == null) break;
        }
        GameUI.updateInfos("Amount", food.size() + "");
        show();
    }

    //按保底数量补齐（供界面定时兜底调用）
    public void ensureMinimum(){
        ensureMinCount(minFoods);
    }

    //清理到期食物：消失后自动按保底数量刷新新的
    public synchronized void sweepExpired(){
        long now = System.currentTimeMillis();
        List<Food> expired = new LinkedList<>();
        for(Iterator<Food> iter = food.iterator(); iter.hasNext();){
            Food node = iter.next();
            if(now >= node.expireAt) expired.add(node);
        }
        for(Food node : expired){
            detachNode(node);
            food.remove(node);
        }
        if(!expired.isEmpty()) ensureMinCount(minFoods);
    }

    //从界面和坐标/标签集合中摘除节点（不改动 food 列表，由调用方决定如何移除）
    private void detachNode(Food node){
        node.label.setVisible(false);
        GameUI.remove(node.label);
        GameUI.setMap(node.coor.x, node.coor.y, 0);//格子复位为空地
        for(int i = 0; i < food_coors.size(); i++){
            if(food_coors.get(i).x == node.coor.x && food_coors.get(i).y == node.coor.y){
                food_coors.remove(i);
                food_labels.remove(i);
                break;
            }
        }
    }

    //查询某格食物种类：6=炸弹，-1=没有食物
    public synchronized int getFoodKind(Pos p){
        for(Food node : food){
            if(node.coor.x == p.x && node.coor.y == p.y) return node.kind;
        }
        return -1;
    }

    /** 查询某格食物得分：-1=无食物，-2=炸弹(死亡)，其余为对应分值；命中后摘除该食物并补齐保底数量 */
    public synchronized int getFoodPoint(Pos p){
        /*给定界面上的一个点，判断该点是否有食物存在，若有，则返回对应食物的得分，否则返回-1
         * 注意coor.x代表横向的序号，从左到右依次为[0,WIDTH-1]
         * coor.y代表纵向的序号，从上到下依次为[0,HEIGHT-1]
         */
        for (Iterator<Food> iter = food.iterator(); iter.hasNext();) {
            Food node = iter.next();
            if(node.coor.x == p.x && node.coor.y == p.y) {
                int kind = node.kind;
                detachNode(node);
                iter.remove();

                if(kind == 6) {//炸弹：返回 -2 表示吃到炸弹，直接死亡
                    return -2;
                }
                int score = point[kind];
                //保证场上食物数量不低于保底值，不足则补充
                ensureMinCount(minFoods);
                return score;//返回该食物对应的分数
            }
        }
        return -1;
    }

    /** 返回当前全部食物坐标的副本（避免外部直接修改内部集合） */
    public synchronized Vector<Pos> getAllFoodCoors(){
        return new Vector<>(food_coors);
    }

    /** 按坐标移除指定食物（被蛇吃到时调用），摘除后补齐保底数量 */
    public synchronized void removeFoodCoor(Pos coor){
        for(Iterator<Food> iter = food.iterator(); iter.hasNext();){
            Food node = iter.next();
            if(node.coor.x == coor.x && node.coor.y == coor.y){
                detachNode(node);
                iter.remove();
                //保证场上食物数量不低于保底值，不足则补充
                ensureMinCount(minFoods);
                return;
            }
        }
    }

    /** 按各食物坐标重新布局并显示对应图标 */
    public void show(){
        for (Food node : food) {
            node.label.setBounds(Util.getPixel(node.coor.y, GameUI.padding, GameUI.pixel_per_unit),
                    Util.getPixel(node.coor.x, GameUI.padding, GameUI.pixel_per_unit), 28, 28);
            node.label.setVisible(true);
        }
    }

    /** 停止到期计时器，移除界面上全部食物并清空内部集合 */
    public void removeAll(){//移除界面上的所有食物图片
        if(expireTimer != null){
            expireTimer.stop();
            expireTimer = null;
        }
        for (Food node : food) {
            GameUI.setMap(node.coor.x, node.coor.y, 0);//地图上的该点重新标记为0
            node.label.setVisible(false);
            GameUI.remove(node.label);
        }
        food.clear();
        food_coors.clear();
        food_labels.clear();
    }

    //食物的数据结构
    public class Food {
        int kind;//食物种类，0-5对应5种不同的食物，见文档说明
        JLabel label;
        Pos coor;//坐标
        long expireAt;//到期时间戳(ms)

        public Food(int kind, Pos coor, ImageIcon icon){
            this.kind = kind;
            label = new JLabel(icon);
            this.coor = coor;
        }
    }
}
