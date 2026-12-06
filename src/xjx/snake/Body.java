package xjx.snake;

import javax.swing.ImageIcon;
import javax.swing.JLabel;

import xjx.game.*;

/** 蛇身体节点：保存该节在网格中的坐标以及对应的界面图片标签 */
public class Body {
    Pos coor;//坐标
    JLabel label;
    /** 按行列号与图标构造身体节点 */
    public Body(int x, int y, ImageIcon icon) {
        coor = new Pos(x,y);
        label = new JLabel(icon);
    }

    /** 按坐标点与图标构造身体节点 */
    public Body(Pos coor, ImageIcon icon){
        this.coor = coor;
        label = new JLabel(icon);
    }

    /** 拷贝已有身体节点的坐标与标签 */
    public Body(Body temp){
        coor = temp.coor;
        label = temp.label;
    }
}
