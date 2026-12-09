package kr.itit.webwidget;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.appwidget.AppWidgetManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** 배치도 하나를 숨은 웹뷰로 열어 이미지로 저장하고, 그 배치도를 쓰는 위젯을 모두 갱신 */
public class RenderJob extends JobService {
    static final int OUT_W = 1080, OUT_H_MAX = 9000;
    private final Map<Integer, Task> tasks = new HashMap<Integer, Task>();

    @Override public boolean onStartJob(JobParameters p) {
        Task t = new Task(p);
        tasks.put(p.getJobId(), t);
        try { t.start(); } catch (Exception e) { t.fail("웹뷰 오류"); }
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) {
        Task t = tasks.remove(p.getJobId());
        if (t != null) t.destroy();
        return false;
    }

    private class Task {
        final JobParameters params;
        final int wid;
        int pid;
        boolean wk, fit, scroll;
        final Handler h = new Handler(Looper.getMainLooper());
        WebView web;
        String sel, hide;
        int viewW, viewH, tries;
        boolean loaded, done, resized, refreshed;
        int blanks;

        Task(JobParameters p) { params = p; wid = p.getJobId(); }

        void start() {
            pid = Store.presetOf(RenderJob.this, wid);
            JSONObject p = Store.get(RenderJob.this, pid);
            if (p == null) { finish(); return; }
            sel = p.optString("sel");
            hide = p.optJSONArray("hide") == null ? "[]" : p.optJSONArray("hide").toString();
            boolean pc = p.optBoolean("pc");
            wk = Store.isWk(p);
            String url = p.optString("url");
            DisplayMetrics dm = getResources().getDisplayMetrics();
            fit = wk || sel.length() == 0;
            if (fit) {
                // 위젯 전용 화면: 위젯 크기 그대로 열면 페이지가 알아서 배치도를 맞춰 줌
                Bundle o = AppWidgetManager.getInstance(RenderJob.this).getAppWidgetOptions(wid);
                int wDp = Math.max(110, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300));
                int hDp = Math.max(60, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160));
                if (Widget.isScroll(RenderJob.this, wid)) hDp = Math.max(hDp, Math.round(wDp * 2.2f));
                viewW = Math.round(wDp * dm.density);
                viewH = Math.round(hDp * dm.density);
                resized = true; // 높이는 위젯 크기로 고정
                if (wk && !url.contains("fit=")) url += (url.contains("?") ? "&" : "?") + "fit=center";
                if (wk && sel.length() == 0) sel = "#groups";
                scroll = Widget.isScroll(RenderJob.this, wid);
                pc = false;
            } else {
                viewW = pc ? Math.round(1280 * dm.density) : dm.widthPixels;
                viewH = dm.heightPixels;
            }
            web = new WebView(getApplicationContext());
            MainActivity.setup(web, pc);
            layout();
            web.setWebViewClient(new WebViewClient() {
                @Override public void onPageFinished(WebView v, String u) {
                    if (loaded) return;
                    loaded = true;
                    h.postDelayed(new Runnable() { public void run() { measure(); } }, 3000);
                }
            });
            web.loadUrl(url);
            h.postDelayed(new Runnable() { public void run() { fail("시간 초과"); } }, 45000);
        }

        void layout() {
            web.measure(View.MeasureSpec.makeMeasureSpec(viewW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(viewH, View.MeasureSpec.EXACTLY));
            web.layout(0, 0, viewW, viewH);
        }

        void measure() {
            if (done) return;
            String js = "(function(){var s=" + JSONObject.quote(sel) + ";"
                    + "(" + hide + ").forEach(function(q){try{var x=document.querySelector(q);if(x)x.style.setProperty('display','none','important');}catch(e){}});"
                    + "var d=document.documentElement,w=window.innerWidth,H=Math.max(d.scrollHeight,document.body?document.body.scrollHeight:0);"
                    + "window.scrollTo(0,0);if(!s)return JSON.stringify([0,0,w," + (fit && !scroll ? "window.innerHeight" : "H") + ",w]);"
                    + "var e=document.querySelector(s);if(!e)return null;"
                    + "var r=e.getBoundingClientRect();if(r.width<2||r.height<2)return null;"
                    + "return JSON.stringify([r.left,r.top,r.width,r.height,w]);})()";
            web.evaluateJavascript(js, new ValueCallback<String>() {
                public void onReceiveValue(String value) { onRect(value); }
            });
        }

        void onRect(String value) {
            if (done) return;
            try {
                Object o = new JSONTokener(value).nextValue();
                if (!(o instanceof String)) {
                    if (++tries < 10) h.postDelayed(new Runnable() { public void run() { measure(); } }, 1500);
                    else fail(wk ? "위젯 주소 확인 필요" : "영역 없음 · 로그인 확인");
                    return;
                }
                JSONArray a = new JSONArray((String) o);
                float k = viewW / (float) a.getDouble(4);
                int need = (int) Math.min(14000, Math.ceil((a.getDouble(1) + a.getDouble(3)) * k) + 2);
                if (!resized && need > viewH) {
                    resized = true;
                    viewH = need;
                    layout();
                    h.postDelayed(new Runnable() { public void run() { measure(); } }, 1500);
                    return;
                }
                if (!refreshed) {
                    // 화면에 안 붙은 웹뷰는 처음 그린 화면(자료 불러오기 전)을 계속 들고 있음.
                    // 크기를 살짝 바꿨다 되돌려 새로 그리게 한 뒤 다시 잼
                    refreshed = true;
                    viewH += 1; layout(); web.invalidate();
                    h.postDelayed(new Runnable() { public void run() {
                        if (done) return;
                        viewH -= 1; layout(); web.invalidate();
                        h.postDelayed(new Runnable() { public void run() { measure(); } }, 1500);
                    } }, 700);
                    return;
                }
                draw((float) a.getDouble(0) * k, (float) a.getDouble(1) * k,
                        (float) a.getDouble(2) * k, (float) Math.min(a.getDouble(3) * k, viewH));
            } catch (Exception e) {
                fail("표시 오류");
            }
        }

        void draw(float x, float y, float w, float hh) throws Exception {
            float s = Math.min(1f, (wk ? 1440 : OUT_W) / w);
            if (hh * s > OUT_H_MAX) s = OUT_H_MAX / hh;
            int bw = Math.max(1, Math.round(w * s)), bh = Math.max(1, Math.round(hh * s));
            Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.drawColor(Color.WHITE);
            c.scale(s, s);
            c.translate(-x, -y);
            web.draw(c);
            Bitmap t = trim(b);
            if (t == null) { // 아직 빈 화면 → 다시 그리게 하고 재시도
                if (++blanks < 4) {
                    refreshed = false;
                    h.postDelayed(new Runnable() { public void run() { measure(); } }, 2500);
                } else fail("빈 화면 · ↻ 다시 시도");
                return;
            }
            b = t;
            bw = b.getWidth(); bh = b.getHeight();
            save(b, Store.render(RenderJob.this, wid));
            if (!Store.full(RenderJob.this, pid).exists() || wk) save(b, Store.full(RenderJob.this, pid)); // 선택 화면 미리보기
            // 스크롤 위젯용 띠
            int stripH = Math.max(200, Math.round(bw * 0.75f)), n = 0;
            for (int top = 0; top < bh; top += stripH, n++)
                save(Bitmap.createBitmap(b, 0, top, bw, Math.min(stripH, bh - top)), Store.strip(RenderJob.this, wid, n));
            for (int i = n; Store.strip(RenderJob.this, wid, i).delete(); i++) { }
            Store.prefs(RenderJob.this).edit().putInt("wn" + wid, n).apply();
            Store.setStatus(RenderJob.this, wid, new SimpleDateFormat("HH:mm", Locale.KOREA).format(new Date()) + " 갱신");
            CookieManager.getInstance().flush();
            Widget.show(RenderJob.this, wid);
            finish();
        }

        /** 둘레의 빈 여백(흰색·아주 옅은 회색)을 잘라 내용이 위젯에 크게 보이게 함 */
        Bitmap trim(Bitmap b) {
            int w = b.getWidth(), h = b.getHeight();
            int[] row = new int[w];
            int top = h, bottom = -1, left = w, right = -1;
            for (int y = 0; y < h; y++) {
                b.getPixels(row, 0, w, 0, y, w, 1);
                for (int x = 0; x < w; x++) {
                    int p = row[x];
                    if (((p >> 16) & 255) < 236 || ((p >> 8) & 255) < 236 || (p & 255) < 236) {
                        if (y < top) top = y;
                        bottom = y;
                        if (x < left) left = x;
                        if (x > right) right = x;
                    }
                }
            }
            if (bottom < 0) return null;
            int pad = Math.max(4, Math.round(Math.min(w, h) * 0.015f));
            left = Math.max(0, left - pad); top = Math.max(0, top - pad);
            right = Math.min(w - 1, right + pad); bottom = Math.min(h - 1, bottom + pad);
            int cw = right - left + 1, ch = bottom - top + 1;
            if (cw >= w - 2 && ch >= h - 2) return b;
            return Bitmap.createBitmap(b, left, top, cw, ch);
        }

        void save(Bitmap b, File f) throws Exception {
            File tmp = new File(f.getPath() + ".tmp");
            FileOutputStream o = new FileOutputStream(tmp);
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
            o.close();
            if (!tmp.renameTo(f)) throw new Exception("save");
        }

        void fail(String message) {
            if (done) return;
            Store.setStatus(RenderJob.this, wid, message);
            Widget.show(RenderJob.this, wid);
            finish();
        }

        void destroy() {
            done = true;
            h.removeCallbacksAndMessages(null);
            if (web != null) { web.stopLoading(); web.destroy(); web = null; }
        }

        void finish() {
            if (done) return;
            destroy();
            tasks.remove(wid);
            jobFinished(params, false);
        }
    }
}
