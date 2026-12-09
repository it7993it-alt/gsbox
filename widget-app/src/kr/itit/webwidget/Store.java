package kr.itit.webwidget;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;

/** 저장된 배치도(프리셋) 목록과 위젯-배치도 연결 */
public class Store {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("w", Context.MODE_PRIVATE); }

    static JSONArray list(Context c) {
        try { return new JSONArray(prefs(c).getString("presets", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    static JSONObject get(Context c, int pid) {
        JSONArray a = list(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optInt("id") == pid) return o;
        }
        return null;
    }

    static synchronized int add(Context c, String name, String url, String sel, boolean pc) {
        return save(c, 0, name, url, sel, new JSONArray(), pc);
    }

    /** pid가 0이면 새로 추가, 아니면 그 배치도를 고침 */
    static synchronized int save(Context c, int pid, String name, String url, String sel, JSONArray hide, boolean pc) {
        SharedPreferences s = prefs(c);
        boolean isNew = pid == 0;
        if (isNew) pid = s.getInt("next", 1000);
        try {
            JSONObject o = new JSONObject().put("id", pid).put("name", name).put("url", url).put("sel", sel)
                    .put("hide", hide).put("pc", pc);
            JSONArray a = list(c), b = new JSONArray();
            for (int i = 0; i < a.length(); i++) b.put(a.optJSONObject(i).optInt("id") == pid ? o : a.optJSONObject(i));
            if (isNew) b.put(o);
            SharedPreferences.Editor e = s.edit().putString("presets", b.toString());
            if (isNew) e.putInt("next", pid + 1);
            e.apply();
        } catch (Exception ignored) { }
        return pid;
    }

    static synchronized void remove(Context c, int pid) {
        JSONArray a = list(c), b = new JSONArray();
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optInt("id") != pid) b.put(a.optJSONObject(i));
        prefs(c).edit().putString("presets", b.toString()).apply();
        full(c, pid).delete();
    }

    static int presetOf(Context c, int wid) { return prefs(c).getInt("p" + wid, 0); }
    static void setPreset(Context c, int wid, int pid) { prefs(c).edit().putInt("p" + wid, pid).apply(); }

    // 상태·이미지는 위젯마다 따로 (같은 배치도라도 위젯 크기에 맞춰 각각 그림)
    static String status(Context c, int wid) { return prefs(c).getString("ws" + wid, "불러오는 중…"); }
    static void setStatus(Context c, int wid, String m) { prefs(c).edit().putString("ws" + wid, m).apply(); }
    static int strips(Context c, int wid) { return prefs(c).getInt("wn" + wid, 0); }

    /** gsbox.kr 위젯 주소(?wk=)는 로그인 없이 열리는 위젯 전용 화면 */
    static boolean isWk(JSONObject p) { return p != null && p.optString("url").contains("wk="); }

    static File full(Context c, int pid) { return new File(c.getFilesDir(), "p" + pid + ".png"); }
    static File render(Context c, int wid) { return new File(c.getFilesDir(), "r" + wid + ".png"); }
    static File strip(Context c, int wid, int i) { return new File(c.getFilesDir(), "t" + wid + "_" + i + ".png"); }
    static File scaled(Context c, int wid) { return new File(c.getFilesDir(), "w" + wid + ".png"); }

    static int findByUrl(Context c, String url) {
        JSONArray a = list(c);
        for (int i = 0; i < a.length(); i++) if (url.equals(a.optJSONObject(i).optString("url"))) return a.optJSONObject(i).optInt("id");
        return 0;
    }

    static Uri uri(File f) {
        return Uri.parse("content://kr.itit.webwidget.img/" + f.getName() + "?t=" + f.lastModified());
    }

    /** 1.0/1.1 버전 위젯 설정을 배치도로 옮김 */
    static void migrate(Context c, int wid) {
        SharedPreferences s = prefs(c);
        String url = s.getString("url" + wid, null);
        if (url == null || s.contains("p" + wid)) return;
        int pid = add(c, "배치도", url, s.getString("sel" + wid, ""), s.getInt("width" + wid, 0) != 0);
        s.edit().putInt("p" + wid, pid).remove("url" + wid).remove("sel" + wid).remove("width" + wid).apply();
    }
}
