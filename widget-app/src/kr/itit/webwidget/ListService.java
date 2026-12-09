package kr.itit.webwidget;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

/** 큰 스크롤 위젯: 배치도를 가로 띠로 잘라 목록으로 보여줌 */
public class ListService extends RemoteViewsService {
    @Override public RemoteViewsFactory onGetViewFactory(Intent i) {
        final Context c = getApplicationContext();
        final int wid = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        return new RemoteViewsFactory() {
            int n;
            public void onCreate() { }
            public void onDataSetChanged() { n = Store.strips(c, wid); }
            public void onDestroy() { }
            public int getCount() { return n; }
            public RemoteViews getViewAt(int pos) {
                RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_row);
                v.setImageViewUri(R.id.row, Store.uri(Store.strip(c, wid, pos)));
                v.setOnClickFillInIntent(R.id.row, new Intent());
                return v;
            }
            public RemoteViews getLoadingView() { return null; }
            public int getViewTypeCount() { return 1; }
            public long getItemId(int pos) { return pos; }
            public boolean hasStableIds() { return false; }
        };
    }
}
