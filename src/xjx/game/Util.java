package xjx.game;

import java.util.Calendar;

public class Util {
    public static String getSysTime(){
        String Time = "";
        Calendar Cld = Calendar.getInstance();
        int YY = Cld.get(Calendar.YEAR) ;
        int MM = Cld.get(Calendar.MONTH)+1;
        int DD = Cld.get(Calendar.DATE);
        int HH = Cld.get(Calendar.HOUR_OF_DAY);
        int mm = Cld.get(Calendar.MINUTE);
        int SS = Cld.get(Calendar.SECOND);
        int MI = Cld.get(Calendar.MILLISECOND);
        Time += YY + "/" + MM + "/" + DD + "-" + HH + ":" + mm + ":" + SS + ":" + MI;

        return Time;
    }

    //注意，序号从0开始
    public static int getPixel(int i, int paddind, int pixels_per_unit) {
        //通过方格序号返回其横坐标
        return 1+paddind+i*pixels_per_unit;
    }

    public static int coor_trans(Pos coor, int cols_per_row){
        //把gamemap里面的二维坐标(x,y)转化成一维坐标
        int x = coor.x, y = coor.y;
        return x * cols_per_row + y;
    }
}
