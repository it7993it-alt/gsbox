package kr.itit.webwidget;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONTokener;

/** 앱 화면(gsbox.kr) + 배치도 만들기 화면 */
public class MainActivity extends Activity {
    private WebView web;
    private EditText address;
    private boolean pc, edit;
    private Button mode;

    static void setup(WebView w, boolean desktop) {
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setUserAgentString(desktop
                ? "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36"
                : WebSettings.getDefaultUserAgent(w.getContext()));
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
    }

    // off: 일반 탐색, pick: 영역 고르기, hide: 눌러서 숨기기
    private static final String PICK =
        "(function(){if(window.__gw)return;var g=window.__gw={el:null,mode:'off',hidden:[]};"
        + "g.path=function(e){var p=[];if(!e)return '';while(e&&e.nodeType==1&&e!=document.body){"
        + "if(e.id){p.unshift('#'+CSS.escape(e.id));return p.join('>');}"
        + "var n=1,s=e;while(s=s.previousElementSibling)n++;p.unshift(e.tagName.toLowerCase()+':nth-child('+n+')');e=e.parentElement;}"
        + "p.unshift('body');return p.join('>');};"
        + "g.mark=function(e){if(g.el)g.el.style.outline=g.old;g.el=e;if(e){g.old=e.style.outline;e.style.outline='4px solid #e11';}};"
        + "g.hideEl=function(q,e){g.hidden.push([q,e,e.style.display]);e.style.setProperty('display','none','important');};"
        + "g.h=function(ev){if(g.mode=='off')return;ev.preventDefault();ev.stopPropagation();var t=ev.target;"
        + "if(g.mode=='hide')g.hideEl(g.path(t),t);else g.mark(t);};"
        + "document.addEventListener('click',g.h,true);"
        + "g.undo=function(){var x=g.hidden.pop();if(x)x[1].style.display=x[2];};"
        + "g.init=function(sel,hide){hide.forEach(function(q){try{var e=document.querySelector(q);if(e)g.hideEl(q,e);}catch(x){}});"
        + "if(sel){try{var e=document.querySelector(sel);if(e)g.mark(e);}catch(x){}}};})()";

    private int pid;
    private static final int FILE_REQ = 7;
    private ValueCallback<android.net.Uri[]> fileCb;
    private android.widget.ProgressBar progress;
    private LinearLayout errorBox;

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == FILE_REQ && fileCb != null) {
            fileCb.onReceiveValue(android.webkit.WebChromeClient.FileChooserParams.parseResult(res, data));
            fileCb = null;
        }
    }
    private String initSel = "", initHide = "[]", initName;
    private Button pickBtn, hideBtn;
    private String jsMode = "off";

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent();
        edit = in.getBooleanExtra("edit", false);
        pc = in.getBooleanExtra("pc", false);
        String start = in.getStringExtra("url");
        pid = in.getIntExtra("pid", 0);
        if (pid != 0 && Store.get(this, pid) != null) {
            org.json.JSONObject p = Store.get(this, pid);
            start = p.optString("url");
            pc = p.optBoolean("pc");
            initSel = p.optString("sel");
            initHide = p.optJSONArray("hide") == null ? "[]" : p.optJSONArray("hide").toString();
            initName = p.optString("name");
        }
        if (start == null) start = edit ? Store.prefs(this).getString("last", "https://gsbox.kr") : "https://gsbox.kr";

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);

        address = new EditText(this);
        address.setSingleLine(true);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setText(start);
        address.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int a, KeyEvent e) { go(); return true; }
        });
        TextView help = new TextView(this);
        help.setPadding(24, 0, 24, 8);
        help.setText("① [영역 선택] 후 창고 터치 → [넓게]로 범위 조절  ② [숨기기] 후 빼고 싶은 버튼 터치  ③ [저장]");

        web = new WebView(this);
        setup(web, pc);
        progress = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        web.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                progress.setProgress(p);
                progress.setVisibility(p < 100 ? View.VISIBLE : View.GONE);
            }
            // 사진·파일 올리기 (현장 사진 등)
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<android.net.Uri[]> cb, FileChooserParams params) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                try { startActivityForResult(params.createIntent(), FILE_REQ); }
                catch (Exception e) { fileCb = null; toast("파일을 고를 수 없어요"); return false; }
                return true;
            }
        });
        web.setWebViewClient(new WebViewClient() {
            // 전화·문자·메일은 해당 앱으로, gsbox.kr 밖의 주소는 브라우저로 (위젯 설정 화면은 그대로)
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                android.net.Uri u = android.net.Uri.parse(url);
                String sc = u.getScheme() == null ? "" : u.getScheme();
                String host = u.getHost() == null ? "" : u.getHost();
                boolean web = sc.equals("http") || sc.equals("https");
                if (web && (edit || host.equals("gsbox.kr") || host.endsWith(".gsbox.kr"))) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { toast("열 수 있는 앱이 없어요"); }
                return true;
            }
            @Override public void onReceivedError(WebView v, android.webkit.WebResourceRequest req, android.webkit.WebResourceError err) {
                if (req.isForMainFrame() && !edit) errorBox.setVisibility(View.VISIBLE);
            }
            @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap f) { errorBox.setVisibility(View.GONE); }
            @Override public void onPageFinished(WebView v, String url) {
                if (edit) {
                    address.setText(url);
                    web.evaluateJavascript(PICK, null);
                    web.evaluateJavascript("window.__gw.init(" + org.json.JSONObject.quote(initSel) + "," + initHide + ")", null);
                    setMode("off");
                }
                CookieManager.getInstance().flush();
            }
        });

        if (edit) { root.addView(address); root.addView(help); }
        root.addView(progress, new LinearLayout.LayoutParams(-1, Math.round(3 * getResources().getDisplayMetrics().density)));
        // 연결 실패 화면
        errorBox = new LinearLayout(this);
        errorBox.setOrientation(LinearLayout.VERTICAL);
        errorBox.setGravity(android.view.Gravity.CENTER);
        errorBox.setBackgroundColor(android.graphics.Color.WHITE);
        errorBox.setVisibility(View.GONE);
        TextView et = new TextView(this);
        et.setText("페이지를 불러오지 못했습니다.\n네트워크 상태를 확인해주세요.");
        et.setGravity(android.view.Gravity.CENTER);
        errorBox.addView(et);
        Button retry = new Button(this);
        retry.setText("다시 시도");
        retry.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { errorBox.setVisibility(View.GONE); web.reload(); } });
        errorBox.addView(retry);
        android.widget.FrameLayout stack = new android.widget.FrameLayout(this);
        stack.addView(web);
        stack.addView(errorBox);
        root.addView(stack, new LinearLayout.LayoutParams(-1, 0, 1));
        if (edit) {
            LinearLayout r1 = row(root), r2 = row(root), r3 = row(root);
            button(r1, "이동", new View.OnClickListener() { public void onClick(View v) { go(); } });
            mode = button(r1, pc ? "PC 보기" : "모바일 보기", new View.OnClickListener() {
                public void onClick(View v) {
                    pc = !pc;
                    mode.setText(pc ? "PC 보기" : "모바일 보기");
                    setup(web, pc);
                    web.reload();
                }
            });
            button(r1, "전체", new View.OnClickListener() {
                public void onClick(View v) {
                    web.evaluateJavascript("window.__gw&&window.__gw.mark(null)", null);
                    initSel = "";
                    toast("페이지 전체를 위젯에 띄워요");
                }
            });
            pickBtn = button(r2, "영역 선택", new View.OnClickListener() {
                public void onClick(View v) { setMode("pick".equals(jsMode) ? "off" : "pick"); }
            });
            button(r2, "넓게", new View.OnClickListener() {
                public void onClick(View v) {
                    web.evaluateJavascript("(function(){var g=window.__gw;if(g&&g.el&&g.el.parentElement&&g.el.parentElement!=document.body)g.mark(g.el.parentElement)})()", null);
                }
            });
            button(r2, "저장", new View.OnClickListener() { public void onClick(View v) { save(); } });
            hideBtn = button(r3, "숨기기", new View.OnClickListener() {
                public void onClick(View v) { setMode("hide".equals(jsMode) ? "off" : "hide"); }
            });
            button(r3, "되돌리기", new View.OnClickListener() {
                public void onClick(View v) { web.evaluateJavascript("window.__gw&&window.__gw.undo()", null); }
            });
        }
        setContentView(root);
        go();
    }

    private void setMode(String m) {
        jsMode = m;
        web.evaluateJavascript("window.__gw&&(window.__gw.mode='" + m + "')", null);
        if (pickBtn == null) return;
        pickBtn.setText("pick".equals(m) ? "선택 끝" : "영역 선택");
        hideBtn.setText("hide".equals(m) ? "숨기기 끝" : "숨기기");
        if ("pick".equals(m)) toast("위젯에 띄울 부분을 터치하세요");
        if ("hide".equals(m)) toast("위젯에서 뺄 버튼·글자를 터치하세요");
    }

    private LinearLayout row(LinearLayout root) { LinearLayout l = new LinearLayout(this); root.addView(l); return l; }

    private Button button(LinearLayout bar, String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(12);
        b.setOnClickListener(l);
        bar.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        return b;
    }

    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); }

    private void go() {
        String u = address.getText().toString().trim();
        if (u.length() == 0) return;
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u;
        if (edit) Store.prefs(this).edit().putString("last", u).apply();
        web.loadUrl(u);
    }

    private void save() {
        web.evaluateJavascript("(function(){var g=window.__gw,e=g&&g.el;"
                + "var t=((e?e.innerText:document.title)||'').trim().split('\\n')[0].slice(0,30);"
                + "return JSON.stringify([g?g.path(g.el):'',t,g?g.hidden.map(function(x){return x[0]}):[]])})()", new ValueCallback<String>() {
            public void onReceiveValue(String value) {
                String sel = "", label = "배치도";
                JSONArray hide = new JSONArray();
                try {
                    JSONArray a = new JSONArray((String) new JSONTokener(value).nextValue());
                    sel = a.optString(0);
                    if (a.optString(1).length() > 0) label = a.optString(1);
                    if (a.optJSONArray(2) != null) hide = a.optJSONArray(2);
                } catch (Exception ignored) { }
                if (initName != null) label = initName;
                ask(sel, label, hide);
            }
        });
    }

    private void ask(final String sel, String label, final JSONArray hide) {
        final EditText name = new EditText(this);
        name.setText(label);
        name.setSelectAllOnFocus(true);
        new AlertDialog.Builder(this).setTitle("배치도 이름").setView(name)
                .setPositiveButton("저장", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String url = web.getUrl();
                        if (url == null) return;
                        String n = name.getText().toString().trim();
                        CookieManager.getInstance().flush();
                        int id = Store.save(MainActivity.this, pid, n.length() == 0 ? "배치도" : n, url, sel, hide, pc);
                        setResult(RESULT_OK, new Intent().putExtra("pid", id).putExtra("edited", pid != 0));
                        finish();
                    }
                }).setNegativeButton("취소", null).show();
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
