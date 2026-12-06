package xjx.game;

/** 网格坐标点：x 为行号，y 为列号，提供坐标加减与相等判断 */
public class Pos {
    public int x;
    public int y;
    /*
    * x,y分别表示该点在数组中的行号和列号
    * */

    public Pos(int x, int y){
        this.x = x;
        this.y = y;
    }

    /** 当前坐标减去另一坐标，返回新坐标 */
    public Pos sub(Pos p){
        return new Pos(this.x-p.x, this.y-p.y);
    }

    /** 当前坐标加上另一坐标，返回新坐标 */
    public Pos add(Pos p){
        return new Pos(this.x+p.x, this.y+p.y);
    }

    /** 判断两个坐标是否相同 */
    public boolean equal(Pos p){
        return p.x == this.x && p.y == this.y;
    }

    public int getX(){
        return this.x;
    }

    public void setX(int x){
        this.x = x;
    }

    public int getY(){
        return this.y;
    }

    public void setY(int y){
        this.y = y;
    }
}
