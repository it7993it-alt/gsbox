package kr.itit.webwidget;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;

/** 위젯을 추가하면 열림: 만들어 둔 배치도 중에서 골라 위젯에 띄움 */
public class PickActivity extends Activity {
    private int wid;
    private LinearLayout box;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        wid = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        setResult(RESULT_CANCELED, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid));
        ScrollView sv = new ScrollView(this);
        sv.setFitsSystemWindows(true);
        sv.setBackgroundColor(Color.rgb(243, 245, 247));
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(16));
        sv.addView(box);
        setContentView(sv);
        build();
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    void build() {
        box.removeAllViews();
        TextView t = new TextView(this);
        t.setText("위젯에 띄울 배치도 선택");
        t.setTextSize(20);
        t.setTextColor(Color.rgb(17, 62, 59));
        t.setPadding(0, 0, 0, dp(4));
        box.addView(t);
        TextView h = new TextView(this);
        h.setText("길게 누르면 수정·삭제할 수 있어요");
        h.setTextColor(Color.GRAY);
        h.setPadding(0, 0, 0, dp(12));
        box.addView(h);

        Button imp = new Button(this);
        imp.setText("⬇ gsbox.kr 위젯 목록 불러오기 (로그인 없이 보기)");
        imp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivityForResult(new Intent(PickActivity.this, ImportActivity.class), 3); }
        });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, -2);
        ilp.bottomMargin = dp(12);
        box.addView(imp, ilp);

        Button link = new Button(this);
        link.setText("🔗 링크 주소로 만들기");
        link.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { askLink(); } });
        box.addView(link, ilp);

        JSONArray a = Store.list(this);
        int cur = Store.presetOf(this, wid);
        for (int i = 0; i < a.length(); i++) box.addView(card(a.optJSONObject(i), cur));

        Button add = new Button(this);
        add.setText("+ 직접 만들기 (로그인 화면에서 영역 고르기)");
        add.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivityForResult(new Intent(PickActivity.this, MainActivity.class).putExtra("edit", true), 1);
            }
        });
        box.addView(add);
    }

    View card(final JSONObject p, int cur) {
        final int pid = p.optInt("id");
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(pid == cur ? 3 : 1), pid == cur ? Color.rgb(46, 212, 192) : Color.rgb(210, 214, 218));
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);

        Bitmap th = thumb(Store.full(this, pid));
        if (th != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(th);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            c.addView(iv, new LinearLayout.LayoutParams(-1, -2));
        } else {
            TextView no = new TextView(this);
            no.setText("미리보기 없음 · 선택하면 불러와요");
            no.setGravity(Gravity.CENTER);
            no.setTextColor(Color.GRAY);
            no.setPadding(0, dp(24), 0, dp(24));
            c.addView(no);
        }
        TextView name = new TextView(this);
        name.setText(p.optString("name") + (Store.isWk(p) ? "  · 로그인 필요 없음" : p.optString("sel").length() == 0 ? "  (페이지 전체)" : ""));
        name.setTextSize(16);
        name.setTextColor(Color.BLACK);
        name.setPadding(0, dp(8), 0, 0);
        c.addView(name);

        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { assign(pid); } });
        c.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                new AlertDialog.Builder(PickActivity.this).setTitle(p.optString("name"))
                        .setItems(new String[] { "수정 (영역·숨기기)", "삭제" }, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                if (w == 0) startActivityForResult(new Intent(PickActivity.this, MainActivity.class)
                                        .putExtra("edit", true).putExtra("pid", pid), 2);
                                else new AlertDialog.Builder(PickActivity.this).setMessage("'" + p.optString("name") + "' 배치도를 삭제할까요?")
                                        .setPositiveButton("삭제", new DialogInterface.OnClickListener() {
                                            public void onClick(DialogInterface d2, int w2) { Store.remove(PickActivity.this, pid); build(); }
                                        }).setNegativeButton("취소", null).show();
                            }
                        }).show();
                return true;
            }
        });
        return c;
    }

    Bitmap thumb(File f) {
        if (!f.exists()) return null;
        try {
            BitmapRegionDecoder d = BitmapRegionDecoder.newInstance(f.getPath(), false);
            int w = d.getWidth(), h = Math.min(d.getHeight(), Math.round(w * 0.7f));
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = w > 1400 ? 2 : 1;
            Bitmap b = d.decodeRegion(new Rect(0, 0, w, h), o);
            d.recycle();
            return b;
        } catch (Exception e) { return null; }
    }

    /** 링크 주소를 붙여넣으면 그 페이지를 위젯에 띄움 */
    void askLink() {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(8), dp(20), 0);
        final android.widget.EditText url = new android.widget.EditText(this);
        url.setHint("https://gsbox.kr/reservation/dashboard.php?wk=…");
        url.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        final android.widget.EditText name = new android.widget.EditText(this);
        name.setHint("위젯 이름 (예: 창고A)");
        // 주소 칸 + [붙여넣기] 버튼 (자동으로 채우지 않음)
        LinearLayout urlRow = new LinearLayout(this);
        urlRow.addView(url, new LinearLayout.LayoutParams(0, -2, 1));
        Button paste = new Button(this);
        paste.setText("붙여넣기");
        paste.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    android.content.ClipboardManager cb = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    CharSequence clip = cb.getPrimaryClip().getItemAt(0).coerceToText(PickActivity.this);
                    if (clip != null && clip.length() > 0) { url.setText(clip.toString().trim()); url.setSelection(url.length()); }
                    else Toast.makeText(PickActivity.this, "복사된 주소가 없어요", Toast.LENGTH_SHORT).show();
                } catch (Exception e) { Toast.makeText(PickActivity.this, "복사된 주소가 없어요", Toast.LENGTH_SHORT).show(); }
            }
        });
        urlRow.addView(paste);
        f.addView(urlRow);
        f.addView(name);
        new AlertDialog.Builder(this).setTitle("링크 주소로 위젯 만들기").setView(f)
                .setPositiveButton("만들기", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String u = url.getText().toString().trim();
                        if (u.length() == 0) return;
                        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u;
                        String n = name.getText().toString().trim();
                        if (n.length() == 0) n = android.net.Uri.parse(u).getHost() == null ? "링크" : android.net.Uri.parse(u).getHost();
                        int pid = Store.findByUrl(PickActivity.this, u);
                        if (pid == 0) pid = Store.save(PickActivity.this, 0, n, u, "", new JSONArray(), false);
                        assign(pid);
                    }
                }).setNegativeButton("취소", null).show();
    }

    void assign(int pid) {
        Store.setPreset(this, wid, pid);
        Store.setStatus(this, wid, "불러오는 중…");
        Widget.show(this, wid);
        Widget.schedule(this, wid);
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid));
        finish();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        int pid = data == null ? 0 : data.getIntExtra("pid", 0);
        if (req == 3) { build(); return; }
        if (res == RESULT_OK && pid != 0 && req == 2) {
            Widget.scheduleAll(this, pid);
            Toast.makeText(this, "수정했어요. 위젯이 곧 바뀌어요", Toast.LENGTH_SHORT).show();
            build();
        } else if (res == RESULT_OK && pid != 0) assign(pid);
        else build();
    }
}
