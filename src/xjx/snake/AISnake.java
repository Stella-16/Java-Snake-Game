package xjx.snake;

import javax.swing.*;
import java.awt.*;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import xjx.game.*;

/** A* 优先队列中的待扩展节点：坐标位置 + 到达该点的代价 */
class pair{
    Pos p;
    double cost;

    pair(Pos p, double cost){
        this.p = p;
        this.cost = cost;
    }

    int compare_min(pair p2){
        return Double.compare(this.cost, p2.cost);
    }
}

/** 一条规划好的路径：节点坐标序列 + 起点到终点的总代价 */
class path{
    Vector<Pos> pos_sets;   //点集合
    Double cost;            //起点到终点的距离，起点为pos_sets中的第一个，终点为pos_sets中的最后一个
    path(Vector<Pos> pos_sets, Double cost){
        this.pos_sets = pos_sets;
        this.cost = cost;
    }

    int campare(path p){return Double.compare(this.cost, p.cost);}
}

/**
 * AI 控制的蛇。
 * 使用 A* 寻路追逐食物，主动避开炸弹、砖墙、箱子与死角；无安全食物路径时向尾巴方向回撤保命。
 * 速度跟随玩家蛇保持同速，撞墙/出界/撞自己/吃炸弹同样淘汰。
 */
public class AISnake {
    private Scene GameUI;//游戏主界面
    private Deque<Body> body = new ConcurrentLinkedDeque<>();//蛇身节点（并发安全，便于玩家蛇随时读取坐标做碰撞判定）
    private final ImageIcon headIcon;
    private final ImageIcon bodyIcon;

    private ScheduledExecutorService executor;
    private volatile Pos lastHead;//上一步的蛇头坐标，用于识别与玩家蛇的对穿

    static Comparator<pair> cmp_min = pair::compare_min;//最小值优先
    static Comparator<path> path_cmp_min = path::campare;

    private int mapCols;//地图一行包含多少列，后面坐标转换的时候要用

    /** 构造 AI 蛇：加载 AI 头/身皮肤，在地图右上角放置蛇头并启动寻路刷新线程 */
    public AISnake(Scene GameUI) {
        this.GameUI = GameUI;
        headIcon = new ImageIcon("head//AI_head.png");
        headIcon.setImage(headIcon.getImage().getScaledInstance(28,28,Image.SCALE_SMOOTH));
        bodyIcon = new ImageIcon("body//AI_body.png");
        bodyIcon.setImage(bodyIcon.getImage().getScaledInstance(28,28,Image.SCALE_SMOOTH));

        int cols = GameUI.getMap()[0].length;
        Body head = new Body(0,cols-1, headIcon);
        body.addFirst(head);
        GameUI.add(head.label);
        head.label.setBounds(Util.getPixel(head.coor.y, GameUI.padding, GameUI.pixel_per_unit),
                Util.getPixel(head.coor.x, GameUI.padding, GameUI.pixel_per_unit), 28, 28);
        GameUI.setMap(0, cols-1, 4);

        mapCols = GameUI.getMap()[0].length;

        run();
    }

    /** 获取当前点上下左右四个方向中可通行的邻居：排除 AI 自身(4)、玩家蛇身(1)、砖墙(3)与箱子(5) */
    private Vector<Pos> getNeighbors(int[][] map, Pos now){
        int rows = map.length, cols = map[0].length;
        Vector<Pos> res = new Vector<>();
        int[][] dir = new int[][]{ {-1, 0}, {1, 0}, {0, -1}, {0, 1} };//上、下、左、右
        for (int i = 0; i < 4; i++) {
            Pos tmp = new Pos(now.x+dir[i][0], now.y+dir[i][1]);
            if (tmp.x >= 0 && tmp.x < rows && tmp.y >= 0 && tmp.y < cols &&
                    map[tmp.x][tmp.y] != 4 && map[tmp.x][tmp.y] != 3 && map[tmp.x][tmp.y] != 5 &&
                    map[tmp.x][tmp.y] != 1 ) {
                //1=玩家蛇身，3=砖墙，4=AI蛇身，5=箱子；双方蛇身都不可穿过
                res.add(tmp);
            }
        }
        return res;
    }

    private double calCost(Pos current, Pos next) {
        //返回曼哈顿距离
        return Math.abs(current.x-next.x) + Math.abs(current.y-next.y);
    }

    //统计 p 除来路 cameFrom 外还剩几个可走方向；0 表示是贴墙/贴身的死路，AI 不主动走进去
    private int openCount(Pos p, Pos cameFrom){
        int[][] map = GameUI.getMap();
        int rows = map.length, cols = map[0].length;
        int[][] dirs = { {-1, 0}, {1, 0}, {0, -1}, {0, 1} };
        int n = 0;
        for(int[] d : dirs){
            int nx = p.x + d[0], ny = p.y + d[1];
            if(nx < 0 || nx >= rows || ny < 0 || ny >= cols) continue;
            if(nx == cameFrom.x && ny == cameFrom.y) continue;
            int v = map[nx][ny];
            if(v == 0 || v == 2) n++;//空地、食物算可走；玩家蛇身(1)、砖墙、箱子、AI身均不可走
        }
        return n;
    }

    //下一步是否留有退路：除来路外至少还有一个可走方向
    private boolean isSafeStep(Pos next, Pos head){
        return openCount(next, head) >= 1;
    }

    private double heuristic(Pos goal, Pos next) {
        //返回曼哈顿距离
        return Math.abs(goal.x - next.x) + Math.abs(goal.y - next.y);
    }

    private Vector<Pos> getBFSPath(Pos start, Pos end){
        Queue<Pos> frontier = new LinkedList<>();
        frontier.add(start);
        HashMap<Integer, Pos> came_from = new HashMap<>();//标记当前点是从哪个结点过来的
        came_from.put(Util.coor_trans(start, mapCols), new Pos(-1, -1));

        while(!frontier.isEmpty()){
            Pos current = frontier.poll();
            Vector<Pos> neighbors = getNeighbors(GameUI.getMap(), current);
            for(Pos next : neighbors){
                if(!came_from.containsKey(Util.coor_trans(next, mapCols))){
                    frontier.add(next);
                    came_from.put(Util.coor_trans(next, mapCols), current);
                }
            }
        }

        if(came_from.containsKey(Util.coor_trans(end, mapCols))){
            //计算路径
            Deque<Pos> res = new LinkedList<>();
            Pos tmp = new Pos(end.x, end.y);
            while(tmp.equal(start)){
                tmp = came_from.get(Util.coor_trans(tmp, mapCols));
                if(tmp == null) break;//前驱链断裂，安全退出
                res.addFirst(tmp);
            }

            Vector<Pos> path = new Vector<>();
            path.addAll(res);
            return path;
        }else{
            return new Vector<Pos>();
        }
    }

    /** A* 寻路：从 start 到 goal，按实际代价 + 曼哈顿启发式代价扩展；找不到返回代价 -1 的空路径 */
    private path AStar(int[][] map, Pos start, Pos goal){
        PriorityQueue<pair> frontier = new PriorityQueue<>(cmp_min);
        frontier.add(new pair(start, 0));
        HashMap<Integer, Pos> came_from = new HashMap<>();//标记当前点是从哪个结点过来的
        came_from.put(Util.coor_trans(start, mapCols), new Pos(-1, -1));
        HashMap<Integer, Double> cost_so_far = new HashMap<>();//从起始点到当前点的代价
        cost_so_far.put(Util.coor_trans(start, mapCols), 0.);

        while(!frontier.isEmpty()){
            pair current = frontier.poll();
            Pos current_pos = current.p;
            if(current_pos.equal(goal)) break;

            Vector<Pos> neighbors = getNeighbors(map, current_pos);
            for (Pos next : neighbors) {
                double new_cost = cost_so_far.get(Util.coor_trans(current_pos, mapCols)) + calCost(current_pos, next);
                if (!came_from.containsKey(Util.coor_trans(next, mapCols)) ||
                        new_cost < cost_so_far.get(Util.coor_trans(next, mapCols))) {
                    cost_so_far.put(Util.coor_trans(next, mapCols), new_cost);

                    double priority = new_cost + heuristic(goal, next);
                    frontier.add(new pair(next, priority));

                    came_from.put(Util.coor_trans(next, mapCols), current_pos);
                }
            }
        }

        if(cost_so_far.getOrDefault(Util.coor_trans(goal, mapCols), -1.) > 0){
            Vector<Pos> pos_sets = getPath(came_from, start, goal);
            return new path(pos_sets, cost_so_far.getOrDefault(Util.coor_trans(goal, mapCols), -1.));
        }else {
            return new path(null, -1.);
        }
    }

    private Vector<Pos> getPath(HashMap<Integer, Pos> came_from, Pos start, Pos goal) {
        Stack<Pos> s = new Stack<>();
        Vector<Pos> pos_sets = new Vector<>();

        Pos tmp = new Pos(goal.x, goal.y);
        while(!tmp.equal(start)){
            s.add(tmp);
            tmp = came_from.get(Util.coor_trans(tmp, mapCols));
            if(tmp == null) break;//前驱链断裂，安全退出，避免空指针/死循环
        }
        s.add(start);

        while(!s.empty()){
            pos_sets.add(s.pop());
        }

        return pos_sets;
    }

    private Deque<Pos> virtualSnake(){
        Deque<Pos> v_snake = new LinkedList<>();
        for(Body tmp : body){
            Pos coor = tmp.coor;
            v_snake.add(new Pos(coor.x, coor.y));
        }
        return v_snake;
    }

    private boolean existPath(Pos start, Pos goal, Deque<Pos> v_snake){//判断从start出发是否存在一条到goal的路
        int rows = GameUI.getMap().length, cols = GameUI.getMap()[0].length;
        int[][] tmpMap = new int[rows][cols];
        for(int i = 0; i < rows; i++){
            tmpMap[i] = GameUI.getMap()[i].clone();//注意，一定要是深度复制，不能影响原来的数组
        }

        //由于v_snake是虚拟蛇，它并没有把自己的身体标记在地图当中，所以这里我们得复制原来的地图，并且把虚拟蛇的身体标记上去
        for(Pos body : v_snake){
            tmpMap[body.x][body.y] = 4;//AI蛇身体标记为4
        }
        Vector<Pos> neighbors = getNeighbors(tmpMap, start);

        if(!neighbors.isEmpty()){
            for(Pos next : neighbors){
                tmpMap[next.x][next.y] = 4;
                tmpMap[goal.x][goal.y] = 0;//goal是蛇尾巴，在蛇移动过程中会空出来
                path p = AStar(tmpMap, next, goal);//使用临时地图进行判断
                if(p.cost > 0) return true;
                else{
                    tmpMap[next.x][next.y] = 0;
                }
            }
        }else{
            tmpMap[goal.x][goal.y] = 4;//没有临近位置可以移动，尾巴重新标记为4
            path p = AStar(tmpMap, start, goal);//使用临时地图进行判断
            return p.cost > 0;
        }

        return false;
    }

    private boolean attemptMove(Pos start, Pos target, Vector<Pos> path_){
        Deque<Pos> v_snake = virtualSnake();
        Vector<Pos> path = new Vector<>();//不要修改path_原来的数据，所以先拷贝一份
        for(Pos p : path_){
            path.add(new Pos(p.x, p.y));
        }

        while(!path.isEmpty()){
            Pos next = path.get(0);
            path.remove(0);

            if(next.equal(start)) continue;

            v_snake.addFirst(next);//添头

            if (!next.equal(target)){//没有吃到食物
                v_snake.pollLast();//去尾
            } else {//吃到了食物
                Pos tail = v_snake.getLast();
                Pos head = v_snake.getFirst();

                //判断是否还存在出去的路
                return existPath(head, tail, v_snake);
            }
        }
        return false;
    }

    private Vector<Pos> getDFSPath(Pos start, Pos end) {
        int[][] map = GameUI.getMap();
        boolean[][] visited = new boolean[map.length][map[0].length];
        Vector<Pos> path = new Vector<>();
        dfs(map, start, end, path, visited);

        return path;
    }

    private boolean dfs(int[][] map, Pos start, Pos end, Vector<Pos> path, boolean[][] visited) {
        if(start.equal(end)){
            return true;
        }

        visited[start.x][start.y] = true;//标记走过
        path.add(start);

        //尝试往周围走一步
        Vector<Pos> neighbors = getNeighbors(map, start);
        for(Pos next : neighbors){
            if(!visited[next.x][next.y]){
                if(dfs(map, next, end, path, visited)){
                    return true;
                }
            }
        }

        //如果能执行到此处，说明上面的邻接点都没法访问到，那么就向上回溯一层
        Pos last = path.lastElement();
        visited[last.x][last.y] = false;
        path.remove(last);
        return false;
    }

    private boolean moveToTail(){
        //移动到尾巴处，优先走路径长、周围开阔的方向，避免把自己逼进墙边死角
        Pos head = body.getFirst().coor;
        Pos tail = body.getLast().coor;
        Vector<Pos> bestPath = null;
        double bestScore = -1;

        Vector<Pos> neighbours = getNeighbors(GameUI.getMap(), tail);
        for(Pos nb : neighbours){
            //注意，由于尾巴在地图中已经被标记为4，所以我们是找不到通往尾巴的路径的
            //所以我们找通往尾巴周围结点的路径
            Vector<Pos> res = getBFSPath(head, nb);
            if(res.size() <= 1) continue;
            Pos next = res.get(1);
            if(!isSafeStep(next, head)) continue;//该步是死路，跳过
            double score = res.size() + openCount(next, head) * 2;//路径越长、方向越开阔越优先
            if(score > bestScore){
                bestPath = res;
                bestScore = score;
            }
        }

        if(bestPath != null){
            moveOneStep(bestPath.get(1));
            return true;
        }else{
            return false;
        }
    }

    //AI 死亡判定：出界、撞砖墙(3)、撞到自己身体(4)、撞到玩家蛇身(1)
    private boolean checkDeath(Pos coor){
        int[][] map = GameUI.getMap();
        int rows = map.length, cols = map[0].length;
        if(coor.x < 0 || coor.x >= rows || coor.y < 0 || coor.y >= cols) return true;
        return map[coor.x][coor.y] == 3 || map[coor.x][coor.y] == 4 || map[coor.x][coor.y] == 1;
    }

    /** 朝 next 移动一步：先做死亡判定，再吃掉食物，最后标记自身；未吃到食物去尾，吃到食物保留尾节并更新长度 */
    private void moveOneStep(Pos next){//朝着next位置移动一步
        Body cur = body.peekFirst();
        if(cur != null) lastHead = new Pos(cur.coor.x, cur.coor.y);//记下移动前的蛇头位置
        if(checkDeath(next)){//撞墙/出界/撞到自己/撞到玩家，直接淘汰
            new Music("music//over.wav").start();
            goDie();
            return;
        }

        //先结算食物：拿到种类并摘除，避免“先标 4 再摘食物”把刚标记的蛇身格擦成空地
        int kind = GameUI.getFoodKind(next);
        if(kind == 5){//吃到炸弹，AI 同样死亡
            new Music("music//over.wav").start();
            GameUI.removeFood(new Pos(next.x, next.y));
            goDie();
            return;
        }
        boolean ate = kind != -1;
        if(ate){
            GameUI.removeFood(new Pos(next.x, next.y));
        }

        Pos next_coor = new Pos(next.x, next.y);
        Body next_node = new Body(next_coor, headIcon);
        GameUI.setMap(next.x, next.y, 4);//先标记地图，再挂蛇身，保证另一条蛇不会走到未标记的身体上
        body.addFirst(next_node);//添头

        next_node.label.setVisible(true);
        GameUI.add(next_node.label);

        if(!ate){//没有吃到食物
            Body tail = body.pollLast();//去尾
            if (tail != null) {
                if(!tail.coor.equal(next_coor)){
                    GameUI.setMap(tail.coor.x, tail.coor.y, 0);
                }
                tail.label.setVisible(false);
                GameUI.remove(tail.label);
            }
        }else{//吃到了食物
            GameUI.updateInfos("AILength", "" + body.size());
        }

        GameUI.checkAIHitPlayer();//按真实坐标复核与玩家蛇的碰撞，防止地图标记滞后造成穿身
    }

    /** AI 蛇头当前坐标 */
    public Pos getHead(){
        Body b = body.peekFirst();
        return b == null ? null : new Pos(b.coor.x, b.coor.y);
    }

    /** AI 蛇尾当前坐标 */
    public Pos getTail(){
        Body b = body.peekLast();
        return b == null ? null : new Pos(b.coor.x, b.coor.y);
    }

    /** 上一步的蛇头坐标，用于识别与玩家蛇互换位置的对穿 */
    public Pos getLastHead(){
        return lastHead;
    }

    /** AI 全身坐标快照，供玩家蛇做碰撞判定 */
    public Vector<Pos> getBodyCoords(){
        Vector<Pos> res = new Vector<>();
        for(Body node : body){
            res.add(new Pos(node.coor.x, node.coor.y));
        }
        return res;
    }

    private void removeAll(){
        for (Body node : body) {
            node.label.setVisible(false);
            GameUI.remove(node.label);
        }
    }

    /** AI 淘汰：关停线程，暂停并标记 ai_die */
    public void goDie(){
        if(GameUI.ai_die) return;//避免同一帧被重复触发
        quit();
        GameUI.pause = true;
        GameUI.quit = true;
        GameUI.ai_die = true;
        GameUI.repaint();
    }

    /** 重新开始：移除界面上的 AI 蛇节点并关停线程 */
    public void restart(){
        removeAll();
        quit();
    }

    /** 关停 AI 移动刷新线程 */
    public void quit(){
        executor.shutdownNow();//退出线程
    }

    /** 按身体节点坐标重新布局 AI 蛇头/蛇身图片 */
    private void show(){
        for (Body node : body) {
            node.label.setBounds(Util.getPixel(node.coor.y, GameUI.padding, GameUI.pixel_per_unit),
                    Util.getPixel(node.coor.x, GameUI.padding, GameUI.pixel_per_unit), 28, 28);
            node.label.setIcon(bodyIcon);
        }
        Body node = body.getFirst();
        node.label.setIcon(headIcon);
    }

    /** 单步决策：枚举所有非炸弹食物并用 A* 寻最短安全路径；都不安全时回撤向尾巴移动，无路可走则淘汰 */
    private void move(){
        Pos head = body.getFirst().coor;
        PriorityQueue<path> all_path = new PriorityQueue<>(path_cmp_min);
        Vector<Pos> food_coors = GameUI.getAllFoodCoor();

        for (Pos food : food_coors) {
            if(GameUI.getFoodKind(food) == 5) continue;//炸弹不作为 AI 目标，主动避开
            Pos goal = new Pos(food.x, food.y);//将这个食物设为目标
            path path_to_food = AStar(GameUI.getMap(), head, goal);//寻找通往这个食物的最短路径
            if(path_to_food.cost > 0){//证明这个路径存在
                all_path.add(path_to_food);
            }
        }

        if(all_path.isEmpty()){//不存在通往任何一个食物的路径，则尝试移动到尾巴位置
            if(!moveToTail()){//无法移动到尾巴
                GameUI.updateInfos("Status", "die");
                System.out.println("unable to find path");
                show();
                GameUI.repaint();
                goDie();
            } else {
                GameUI.updateInfos("Status", "wander");
            }
        } else {
            while(!all_path.isEmpty()){
                path p = all_path.poll();
                Vector<Pos> path_to_goal = p.pos_sets;
                Pos goal = path_to_goal.lastElement();

                if(attemptMove(head, goal, path_to_goal)){//能够安全到达这个食物
                    Pos next = path_to_goal.get(1);//通往食物路径的下一步位置
                    if(!isSafeStep(next, head)) continue;//下一步是死角，不主动往里钻
                    moveOneStep(next);
                    GameUI.updateInfos("Status", "eat");
                    return;
                }
            }

            //执行到此处，说明通往所有食物的路径都是不安全的
            //那么，此时应该尝试移动到蛇尾巴位置
            if(!moveToTail()){//无法移动到尾巴
                System.out.println("unable to find path");
                show();
                GameUI.repaint();
                goDie();
            }else {
                GameUI.updateInfos("Status", "wander");
            }
        }
    }

    //AI跟随玩家蛇的当前速度；没有玩家蛇(纯AI模式)时用默认50ms
    private int currentSpeed(){
        PlayerSnake p = GameUI.getSnake();
        if(p != null) return p.getSpeed();
        return 50;
    }

    /** 启动单线程定时刷新：跟随玩家蛇速度循环寻路移动并重绘 */
    private void run(){
        final ScheduledExecutorService ex = Executors.newSingleThreadScheduledExecutor();
        executor = ex;
        //每轮循环重新读取玩家蛇速度，双方保持同速；玩家提速时AI同步提速
        ex.submit(() -> {
            while(!ex.isShutdown()){
                long start = System.currentTimeMillis();
                if(!GameUI.pause && !GameUI.quit){
                    move();
                    show();
                }
                long cost = System.currentTimeMillis() - start;
                long sleep = currentSpeed() - cost;
                if(sleep < 5) sleep = 5;
                try{
                    Thread.sleep(sleep);
                }catch(InterruptedException e){
                    break;
                }
            }
        });
    }
}
