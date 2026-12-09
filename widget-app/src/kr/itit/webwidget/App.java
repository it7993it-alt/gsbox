package kr.itit.webwidget;

import android.app.Application;
import android.webkit.WebView;

public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        WebView.enableSlowWholeDocumentDraw();
    }
}
