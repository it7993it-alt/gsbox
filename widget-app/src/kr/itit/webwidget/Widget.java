package kr.itit.webwidget;

import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.widget.RemoteViews;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

public class Widget extends AppWidgetProvider {
    static final String REFRESH = "kr.itit.webwidget.REFRESH";
    static final int IMMUTABLE = 0x04000000, MUTABLE = 0x02000000;
    static final Class<?>[] KINDS = { Widget.class, W22.class, W43.class, W44.class, WScroll.class };

    static List<Integer> widgetsOf(Context c, int pid) {
        List<Integer> r = new ArrayList<Integer>();
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (Class<?> k : KINDS)
            for (int id : m.getAppWidgetIds(new ComponentName(c, k)))
                if (pid == 0 || Store.presetOf(c, id) == pid) r.add(id);
        return r;
    }

    static boolean isScroll(Context c, int wid) {
        AppWidgetProviderInfo info = AppWidgetManager.getInstance(c).getAppWidgetInfo(wid);
        return info != null && info.provider.getClassName().endsWith("WScroll");
    }

    /** 위젯 하나를 다시 그리도록 예약 */
    static void schedule(Context c, int wid) {
        if (Store.get(c, Store.presetOf(c, wid)) == null) return;
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        js.schedule(new JobInfo.Builder(wid, new ComponentName(c, RenderJob.class))
                .setOverrideDeadline(0).build());
    }

    static void scheduleAll(Context c, int pid) {
        for (int id : widgetsOf(c, pid)) { Store.setStatus(c, id, "불러오는 중…"); show(c, id); schedule(c, id); }
    }

    static PendingIntent openIntent(Context c, int wid, int pid, boolean mutable) {
        Intent open = new Intent(c, MainActivity.class);
        JSONObject p = Store.get(c, pid);
        if (p != null) open.putExtra("url", p.optString("url")).putExtra("pc", p.optBoolean("pc"));
        open.setData(Uri.parse("gw://open/" + wid));
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return PendingIntent.getActivity(c, wid, open, PendingIntent.FLAG_UPDATE_CURRENT | (mutable ? MUTABLE : IMMUTABLE));
    }

    /** 위젯 하나를 현재 저장된 이미지로 다시 그림 */
    static void show(Context c, int wid) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        boolean scroll = isScroll(c, wid);
        int pid = Store.presetOf(c, wid);
        RemoteViews v = new RemoteViews(c.getPackageName(), scroll ? R.layout.widget_scroll : R.layout.widget);

        Intent pick = new Intent(c, PickActivity.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid)
                .setData(Uri.parse("gw://pick/" + wid)).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.status, PendingIntent.getActivity(c, wid, pick, PendingIntent.FLAG_UPDATE_CURRENT | IMMUTABLE));
        Intent r = new Intent(c, Widget.class).setAction(REFRESH).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid).setData(Uri.parse("gw://refresh/" + wid));
        v.setOnClickPendingIntent(R.id.refresh, PendingIntent.getBroadcast(c, wid, r, PendingIntent.FLAG_UPDATE_CURRENT | IMMUTABLE));
        JSONObject p = Store.get(c, pid);
        v.setTextViewText(R.id.status, p == null ? "배치도 선택" : p.optString("name") + " · " + Store.status(c, wid));

        if (scroll) {
            Intent svc = new Intent(c, ListService.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid)
                    .setData(Uri.parse("gw://list/" + wid));
            v.setRemoteAdapter(R.id.list, svc);
            v.setEmptyView(R.id.list, R.id.empty);
            v.setPendingIntentTemplate(R.id.list, openIntent(c, wid, pid, true));
            m.updateAppWidget(wid, v);
            m.notifyAppWidgetViewDataChanged(wid, R.id.list);
            return;
        }
        v.setOnClickPendingIntent(R.id.img, openIntent(c, wid, pid, false));
        File f = Store.render(c, wid);
        if (p != null && f.exists()) {
            File out = fit(c, m, wid, f);
            if (out != null) v.setImageViewUri(R.id.img, Store.uri(out));
        }
        m.updateAppWidget(wid, v);
    }

    /** 위젯 칸 크기에 맞춰 줄인 이미지를 만듦 */
    static File fit(Context c, AppWidgetManager m, int wid, File src) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(src.getPath(), o);
            Bundle opt = m.getAppWidgetOptions(wid);
            DisplayMetrics dm = c.getResources().getDisplayMetrics();
            float boxW = Math.max(opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250), opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 250)) * dm.density;
            float boxH = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 200) * dm.density;
            float s = Math.min(1f, Math.min(boxW / o.outWidth, boxH / o.outHeight));
            if (s >= 0.99f) return src;
            o = new BitmapFactory.Options();
            o.inSampleSize = 1;
            while (o.inSampleSize * 2 * s <= 1f) o.inSampleSize *= 2;
            Bitmap b = BitmapFactory.decodeFile(src.getPath(), o);
            int w = Math.max(1, Math.round(b.getWidth() * s * Math.max(1, o.inSampleSize)));
            int h = Math.max(1, Math.round(b.getHeight() * s * Math.max(1, o.inSampleSize)));
            Bitmap sb = Bitmap.createScaledBitmap(b, w, h, true);
            File out = Store.scaled(c, wid), tmp = new File(out.getPath() + ".tmp");
            FileOutputStream fo = new FileOutputStream(tmp);
            sb.compress(Bitmap.CompressFormat.PNG, 100, fo);
            fo.close();
            tmp.renameTo(out);
            return out;
        } catch (Exception e) { return src; }
    }

    @Override public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        if (REFRESH.equals(i.getAction())) {
            int id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
            Store.setStatus(c, id, "불러오는 중…");
            show(c, id);
            schedule(c, id);
        }
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) {
            Store.migrate(c, id);
            show(c, id);
            schedule(c, id);
        }
    }

    // 크기를 바꾸면 그 크기에 맞춰 다시 그림
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { show(c, id); schedule(c, id); }

    @Override public void onDeleted(Context c, int[] ids) {
        for (int id : ids) {
            Store.prefs(c).edit().remove("p" + id).remove("ws" + id).remove("wn" + id).apply();
            Store.scaled(c, id).delete();
            Store.render(c, id).delete();
            for (int i = 0; Store.strip(c, id, i).delete(); i++) { }
        }
    }
}
