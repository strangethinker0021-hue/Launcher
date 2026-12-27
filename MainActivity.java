package com.example.textlauncher;

import android.app.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private final List<ResolveInfo> all = new ArrayList<>(), shown = new ArrayList<>();
    private LinearLayout home, drawer, dock;
    private EditText search;
    private BaseAdapter adapter;
    private float downY;
    private final Map<String, android.graphics.drawable.Drawable> icons = new HashMap<>();
    private final Map<String, String> labels = new HashMap<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        fastRefresh();

        home = column();
        TextClock time = clock("hh\nmm", "HH\nmm", 96);
        time.setTypeface(android.graphics.Typeface.create("sans-serif-thin", 0));
        time.setLineSpacing(0, 0.85f);
        time.setPadding(0, dp(40), 0, dp(8));
        home.addView(time);
        TextClock date = clock("EEE, d MMMM", "EEE, d MMMM", 16);
        date.setBackground(round(0x44000000));
        date.setPadding(dp(18), dp(8), dp(18), dp(8));
        home.addView(date, new LinearLayout.LayoutParams(-2, -2));
        home.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        TextView hint = text("\u2303  Swipe up for apps", 14);
        hint.setOnClickListener(v -> showDrawer(true));
        hint.setPadding(0, dp(12), 0, dp(12));
        home.addView(hint);
        dock = new LinearLayout(this);
        dock.setBackground(round(0x55000000));
        dock.setPadding(dp(8), dp(12), dp(8), dp(12));
        home.addView(dock, margins(-1, -2));
        home.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                downY = e.getRawY();
                return true;
            }
            float pull = downY - e.getRawY();
            if (e.getAction() == MotionEvent.ACTION_MOVE && pull > 0) {
                float h = home.getHeight(), p = Math.min(1, pull * 2 / h);
                drawer.animate().cancel();
                drawer.setVisibility(View.VISIBLE);
                drawer.setTranslationY(h * (1 - p));
                drawer.setAlpha(1);
                home.setAlpha(1 - p);
            } else if (e.getAction() == MotionEvent.ACTION_UP
                    || e.getAction() == MotionEvent.ACTION_CANCEL) {
                showDrawer(pull > dp(80));
            }
            return true;
        });

        drawer = column();
        drawer.setClickable(true);
        drawer.setBackground(round(0xE6121418));
        GridView grid = new GridView(this);
        grid.setNumColumns(4);
        grid.setVerticalSpacing(dp(20));
        grid.setPadding(dp(8), dp(24), dp(8), dp(8));
        adapter = new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) {
                ResolveInfo r = shown.get(i);
                if (old == null) return icon(r);
                LinearLayout box = (LinearLayout) old;
                ((ImageView) box.getChildAt(0)).setImageDrawable(picture(r));
                ((TextView) box.getChildAt(1)).setText(label(r));
                return box;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((a, v, i, id) -> open(shown.get(i), v));
        grid.setOnItemLongClickListener((a, v, i, id) -> { menu(shown.get(i)); return true; });
        grid.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        grid.setVerticalScrollBarEnabled(false);
        final float[] start = new float[1];
        grid.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) start[0] = e.getRawY();
            if (e.getAction() == MotionEvent.ACTION_UP && !grid.canScrollVertically(-1)
                    && e.getRawY() - start[0] > dp(100)) showDrawer(false);
            return false;
        });
        drawer.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));

        search = new EditText(this);
        search.setHint("Search apps");
        search.setSingleLine();
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(Color.LTGRAY);
        search.setBackground(round(0x33FFFFFF));
        search.setPadding(dp(20), dp(12), dp(20), dp(12));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { filter(); }
            public void afterTextChanged(Editable s) {}
        });
        drawer.addView(search, margins(-1, -2));

        root.addView(home, new FrameLayout.LayoutParams(-1, -1));
        root.addView(drawer, new FrameLayout.LayoutParams(-1, -1));
        drawer.setVisibility(View.GONE);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        all.clear();
        icons.clear();
        labels.clear();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : getPackageManager().queryIntentActivities(i, 0))
            if (!r.activityInfo.packageName.equals(getPackageName())) all.add(r);
        all.sort((a, b) -> label(a).compareToIgnoreCase(label(b)));
        filter();
        fillDock();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        showDrawer(false);
    }

    @Override
    public void onBackPressed() {
        showDrawer(false);
    }

    private void showDrawer(boolean show) {
        float h = getResources().getDisplayMetrics().heightPixels;
        android.view.animation.DecelerateInterpolator ease =
            new android.view.animation.DecelerateInterpolator(2f);
        drawer.animate().cancel();
        if (show) {
            if (drawer.getVisibility() != View.VISIBLE) {
                drawer.setVisibility(View.VISIBLE);
                drawer.setTranslationY(h / 4);
                drawer.setAlpha(0);
            }
            drawer.animate().translationY(0).alpha(1).setDuration(280)
                .setInterpolator(ease).withEndAction(null);
            home.animate().alpha(0).setDuration(200);
        } else {
            search.setText("");
            home.animate().alpha(1).setDuration(250);
            if (drawer.getVisibility() == View.VISIBLE)
                drawer.animate().translationY(h / 3).alpha(0).setDuration(220)
                    .setInterpolator(ease)
                    .withEndAction(() -> drawer.setVisibility(View.GONE));
        }
    }

    private void fastRefresh() {
        Display display = getWindowManager().getDefaultDisplay();
        Display.Mode now = display.getMode(), best = now;
        for (Display.Mode m : display.getSupportedModes())
            if (m.getPhysicalWidth() == now.getPhysicalWidth()
                    && m.getPhysicalHeight() == now.getPhysicalHeight()
                    && m.getRefreshRate() > best.getRefreshRate()) best = m;
        WindowManager.LayoutParams p = getWindow().getAttributes();
        p.preferredDisplayModeId = best.getModeId();
        getWindow().setAttributes(p);
    }

    private void filter() {
        String q = search.getText().toString().toLowerCase();
        shown.clear();
        for (ResolveInfo r : all)
            if (label(r).toLowerCase().contains(q)) shown.add(r);
        adapter.notifyDataSetChanged();
    }

    private Set<String> saved() {
        return new HashSet<>(getPreferences(MODE_PRIVATE).getStringSet("dock", new HashSet<>()));
    }

    private void fillDock() {
        dock.removeAllViews();
        Set<String> pins = saved();
        for (ResolveInfo r : all) {
            if (!pins.contains(r.activityInfo.name)) continue;
            View v = icon(r);
            v.setOnClickListener(x -> open(r, x));
            v.setOnTouchListener((x, e) -> {
                float to = e.getAction() == MotionEvent.ACTION_DOWN ? 0.88f : 1f;
                x.animate().scaleX(to).scaleY(to).setDuration(120);
                return false;
            });
            v.setOnLongClickListener(x -> { menu(r); return true; });
            dock.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
        }
        if (dock.getChildCount() == 0)
            dock.addView(text("Long-press an app to add it here", 14),
                new LinearLayout.LayoutParams(-1, -2));
    }

    private void menu(ResolveInfo r) {
        Set<String> pins = saved();
        String id = r.activityInfo.name;
        boolean pinned = pins.contains(id);
        String[] items = { pinned ? "Remove from dock" : "Add to dock", "App info" };
        new AlertDialog.Builder(this).setTitle(label(r)).setItems(items, (d, which) -> {
            if (which == 1) {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + r.activityInfo.packageName)));
                return;
            }
            if (pinned) pins.remove(id);
            else if (dock.getChildCount() < 4 || pins.size() < 4) pins.add(id);
            else Toast.makeText(this, "Dock is full", Toast.LENGTH_SHORT).show();
            getPreferences(MODE_PRIVATE).edit().putStringSet("dock", pins).apply();
            fillDock();
        }).show();
    }

    private void open(ResolveInfo r, View from) {
        Bundle grow = ActivityOptions.makeScaleUpAnimation(
            from, 0, 0, from.getWidth(), from.getHeight()).toBundle();
        startActivity(new Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(r.activityInfo.packageName, r.activityInfo.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), grow);
    }

    private View icon(ResolveInfo r) {
        LinearLayout box = column();
        ImageView image = new ImageView(this);
        image.setImageDrawable(picture(r));
        box.addView(image, new LinearLayout.LayoutParams(dp(56), dp(56)));
        TextView name = text(label(r), 12);
        name.setSingleLine();
        name.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(name);
        return box;
    }

    private String label(ResolveInfo r) {
        return labels.computeIfAbsent(r.activityInfo.name,
            k -> r.loadLabel(getPackageManager()).toString());
    }

    private android.graphics.drawable.Drawable picture(ResolveInfo r) {
        return icons.computeIfAbsent(r.activityInfo.name,
            k -> r.loadIcon(getPackageManager()));
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        return l;
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(6, 0, 2, Color.BLACK);
        return t;
    }

    private TextClock clock(String f12, String f24, int size) {
        TextClock c = new TextClock(this);
        c.setFormat12Hour(f12);
        c.setFormat24Hour(f24);
        c.setTextSize(size);
        c.setTextColor(Color.WHITE);
        c.setGravity(Gravity.CENTER);
        c.setShadowLayer(8, 0, 2, Color.BLACK);
        return c;
    }

    private GradientDrawable round(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(28));
        return g;
    }

    private LinearLayout.LayoutParams margins(int w, int h) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(12), dp(8), dp(12), dp(12));
        return p;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
