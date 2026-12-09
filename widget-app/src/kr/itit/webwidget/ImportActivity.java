package kr.itit.webwidget;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONTokener;

/** gsbox.kr 관리자 '배치도 위젯' 화면에서 만들어 둔 위젯 주소(?wk=)를 가져옴. 가져온 주소는 로그인 없이 열림 */
public class ImportActivity extends Activity {
    static final String[] PAGES = {
        "https://gsbox.kr/admin/reservation/layout_widgets.php",
        "https://gsbox.kr/admin/layout_widgets.php"
    };
    static final String READ = "(function(){return JSON.stringify(Array.prototype.map.call("
        + "document.querySelectorAll('.wg:not(.off)'),function(x){var n=x.querySelector('.name'),u=x.querySelector('.url input');"
        + "return [n?n.textContent.trim():'',u?u.value:'']}))})()";

    private WebView web;
    private TextView info;
    private int page, added, found;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        info = new TextView(this);
        info.setPadding(24, 16, 24, 16);
        info.setTextColor(Color.rgb(17, 62, 59));
        info.setText("gsbox.kr 위젯 목록을 불러오는 중…");
        root.addView(info);
        web = new WebView(this);
        MainActivity.setup(web, false);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) { onPage(url); }
        });
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(this);
        Button again = new Button(this);
        again.setText("로그인 했어요 · 다시 불러오기");
        again.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { web.loadUrl(PAGES[page]); } });
        bar.addView(again, new LinearLayout.LayoutParams(0, -2, 1));
        Button skip = new Button(this);
        skip.setText("건너뛰기 / 완료");
        skip.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { next(); } });
        bar.addView(skip, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(bar);
        setContentView(root);
        web.loadUrl(PAGES[0]);
    }

    private void onPage(String url) {
        CookieManager.getInstance().flush();
        if (url == null || !url.contains("layout_widgets.php")) {
            info.setText((page == 0 ? "창고예약" : "창고관리") + " 관리자로 로그인해 주세요. 로그인한 뒤 [로그인 했어요]를 누르세요. (목록을 가져올 때만 로그인이 필요해요)");
            return;
        }
        web.evaluateJavascript(READ, new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                try {
                    JSONArray a = new JSONArray((String) new JSONTokener(v).nextValue());
                    for (int i = 0; i < a.length(); i++) {
                        JSONArray x = a.getJSONArray(i);
                        String name = x.optString(0), u = x.optString(1);
                        if (!u.contains("wk=")) continue;
                        found++;
                        if (Store.findByUrl(ImportActivity.this, u) == 0) {
                            Store.save(ImportActivity.this, 0, name.length() == 0 ? "배치도 위젯" : name, u, "", new JSONArray(), false);
                            added++;
                        }
                    }
                } catch (Exception ignored) { }
                next();
            }
        });
    }

    private void next() {
        if (++page < PAGES.length) { web.loadUrl(PAGES[page]); return; }
        Toast.makeText(this, "위젯 " + found + "개 확인 · 새로 " + added + "개 추가", Toast.LENGTH_LONG).show();
        setResult(RESULT_OK);
        finish();
    }
}
