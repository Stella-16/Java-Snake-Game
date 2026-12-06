package xjx.game;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class HighScore {
    private static final String FILE = "highscore.txt";
    private static final int MAX_KEEP = 5;
    private static final List<Integer> scores = load();

    private static List<Integer> load() {
        List<Integer> list = new ArrayList<>();
        File f = new File(FILE);
        if (!f.exists()) return list;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(f));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                try {
                    int v = Integer.parseInt(line);
                    if (v > 0) list.add(v);
                } catch (NumberFormatException e) {
                    //忽略无法解析的行，保证旧格式文件也能读
                }
            }
        } catch (Exception e) {
            return new ArrayList<>();
        } finally {
            if (r != null) try { r.close(); } catch (Exception e) { }
        }
        Collections.sort(list, Collections.reverseOrder());
        while (list.size() > MAX_KEEP) list.remove(list.size() - 1);
        return list;
    }

    private static void save() {
        PrintWriter w = null;
        try {
            w = new PrintWriter(new FileWriter(FILE));
            for (Integer v : scores) w.println(v);
            w.flush();
        } catch (Exception e) {
            //存档失败不影响游戏
        } finally {
            if (w != null) w.close();
        }
    }

    /** 历史最高分（榜单第一），无记录时为 0 */
    public static int get() {
        return scores.isEmpty() ? 0 : scores.get(0);
    }

    /** 历史榜单快照（从高到低，最多 5 条） */
    public static List<Integer> top() {
        return new ArrayList<>(scores);
    }

    /** 提交本局得分：进入前 5 名则写入文件并返回其在榜上的名次，未上榜返回 -1 */
    public static int submit(int score) {
        if (score <= 0) return -1;
        boolean entered = scores.size() < MAX_KEEP || score > scores.get(scores.size() - 1);
        if (!entered) return -1;

        scores.add(score);
        Collections.sort(scores, Collections.reverseOrder());
        while (scores.size() > MAX_KEEP) scores.remove(scores.size() - 1);
        save();

        for (int i = 0; i < scores.size(); i++) {
            if (scores.get(i) == score) return i + 1;
        }
        return -1;
    }
}
