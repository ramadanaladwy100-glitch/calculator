package com.simplecalc.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import javax.crypto.SecretKey;

public class VaultActivity extends Activity {
    private static final int REQ_IMPORT = 41;
    private static final String TAB_IMAGES = "image";
    private static final String TAB_VIDEOS = "video";
    private static final String TAB_APPS = "apps";

    private VaultStore store;
    private VaultPrefs prefs;
    private GridView grid;
    private TextView empty;
    private TextView hint;
    private TextView[] tabs;
    private String tab = TAB_IMAGES;
    private MediaAdapter mediaAdapter;
    private AppsAdapter appsAdapter;
    private int cellSize = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = VaultStore.get(this);
        prefs = new VaultPrefs(this);
        if (!store.isOpen()) {
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        cellSize = (getResources().getDisplayMetrics().widthPixels
                - Ui.dp(this, 24) - Ui.dp(this, 12)) / 3;
        setContentView(build());
        refresh();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) store.lock();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!store.isOpen()) {
            finish();
            return;
        }
        refresh();
    }

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setFitsSystemWindows(true);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(this, 16);
        bar.setPadding(pad, Ui.dp(this, 12), pad, Ui.dp(this, 8));

        TextView title = new TextView(this);
        title.setText("الخزنة");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(22);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView add = new TextView(this);
        add.setText("+");
        add.setTextSize(26);
        add.setTextColor(0xFF16130E);
        add.setGravity(Gravity.CENTER);
        add.setBackground(Ui.pressable(this, Ui.round(Ui.KEY_EQ, Ui.dp(this, 22))));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44));
        alp.setMargins(Ui.dp(this, 8), 0, 0, 0);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (TAB_APPS.equals(tab)) pickApp();
                else startImport();
            }
        });
        bar.addView(add, alp);

        TextView more = new TextView(this);
        more.setText("⋮");
        more.setTextSize(24);
        more.setTextColor(Ui.TEXT);
        more.setGravity(Gravity.CENTER);
        more.setBackground(Ui.pressable(this, Ui.round(Ui.KEY_FUNC, Ui.dp(this, 22))));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44));
        mlp.setMargins(Ui.dp(this, 8), 0, 0, 0);
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMenu(); }
        });
        bar.addView(more, mlp);
        root.addView(bar);

        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setPadding(pad, 0, pad, Ui.dp(this, 8));
        String[] labels = {"صور", "فيديوهات", "تطبيقات"};
        tabs = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final String key = i == 0 ? TAB_IMAGES : i == 1 ? TAB_VIDEOS : TAB_APPS;
            TextView t = new TextView(this);
            t.setText(labels[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(15);
            t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    tab = key;
                    refresh();
                }
            });
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            tabs[i] = t;
            tabRow.addView(t, tlp);
        }
        root.addView(tabRow);

        FrameLayout content = new FrameLayout(this);
        grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setHorizontalSpacing(Ui.dp(this, 6));
        grid.setVerticalSpacing(Ui.dp(this, 6));
        grid.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 12));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        content.addView(grid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        empty = new TextView(this);
        empty.setTextColor(Ui.TEXT_DIM);
        empty.setTextSize(15);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(Ui.dp(this, 32), 0, Ui.dp(this, 32), 0);
        content.addView(empty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        hint = new TextView(this);
        hint.setTextColor(Ui.TEXT_DIM);
        hint.setTextSize(12);
        hint.setPadding(pad, Ui.dp(this, 8), pad, Ui.dp(this, 14));
        root.addView(hint);
        return root;
    }

    private void refresh() {
        for (int i = 0; i < tabs.length; i++) {
            String key = i == 0 ? TAB_IMAGES : i == 1 ? TAB_VIDEOS : TAB_APPS;
            boolean on = key.equals(tab);
            tabs[i].setTextColor(on ? Ui.KEY_EQ : Ui.TEXT_DIM);
            tabs[i].setBackground(Ui.round(on ? 0xFF1E1F25 : Color.TRANSPARENT, Ui.dp(this, 12)));
        }
        hint.setVisibility(TAB_APPS.equals(tab) ? View.VISIBLE : View.GONE);
        hint.setText("التطبيقات دي بتفتح من جوه الخزنة. أندرويد مش بيسمح لأي تطبيق يشيل أيقونة تطبيق تاني من الشاشة، "
                + "فالأيقونة الأصلية بتفضل زي ما هي.");

        if (TAB_APPS.equals(tab)) {
            appsAdapter = new AppsAdapter();
            grid.setAdapter(appsAdapter);
            grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                    if (pos == appsAdapter.getCount() - 1) {
                        pickApp();
                    } else {
                        launch(appsAdapter.pkgAt(pos));
                    }
                }
            });
            grid.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
                @Override public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                    if (pos == appsAdapter.getCount() - 1) return true;
                    final String pkg = appsAdapter.pkgAt(pos);
                    new AlertDialog.Builder(VaultActivity.this)
                            .setMessage("تشيل التطبيق من الخزنة؟")
                            .setPositiveButton("شيل", new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int w) {
                                    store.unpin(pkg);
                                    refresh();
                                }
                            })
                            .setNegativeButton("لأ", null)
                            .show();
                    return true;
                }
            });
            empty.setText("مفيش تطبيقات متخزنة.\nدوس + واختار تطبيق.");
            empty.setVisibility(appsAdapter.getCount() <= 1 ? View.VISIBLE : View.GONE);
        } else {
            mediaAdapter = new MediaAdapter(tab);
            grid.setAdapter(mediaAdapter);
            grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                    Intent i = new Intent(VaultActivity.this, ViewerActivity.class);
                    i.putExtra("id", mediaAdapter.itemAt(pos).id);
                    startActivity(i);
                }
            });
            grid.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
                @Override public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                    showItemMenu(mediaAdapter.itemAt(pos));
                    return true;
                }
            });
            boolean isImages = TAB_IMAGES.equals(tab);
            empty.setText(isImages ? "مفيش صور لسه.\nدوس + واختار صور من الاستوديو."
                    : "مفيش فيديوهات لسه.\nدوس + واختار فيديوهات من الاستوديو.");
            empty.setVisibility(mediaAdapter.getCount() == 0 ? View.VISIBLE : View.GONE);
        }
    }

    private void showItemMenu(final VaultStore.Item item) {
        String[] options = {"تصدير للاستوديو", "حذف نهائي"};
        new AlertDialog.Builder(this)
                .setTitle(item.name)
                .setItems(options, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (which == 0) export(item);
                        else confirmDelete(item);
                    }
                })
                .show();
    }

    private void confirmDelete(final VaultStore.Item item) {
        new AlertDialog.Builder(this)
                .setMessage("هيتحذف خلاص ومش هيرجع. متأكد؟")
                .setPositiveButton("احذف", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        store.delete(item.id);
                        refresh();
                        Toast.makeText(VaultActivity.this, "اتحذف", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("لأ", null)
                .show();
    }

    private void export(final VaultStore.Item item) {
        if (Build.VERSION.SDK_INT <= 28
                && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 77);
            Toast.makeText(this, "وافق على التخزين وبعدين جرب تاني", Toast.LENGTH_LONG).show();
            return;
        }
        final ProgressDialog pd = busy("بيتصدر...");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    store.export(item);
                    done(pd, "اتحفظ في الاستوديو");
                } catch (Throwable t) {
                    done(pd, "التصدير فشل");
                }
            }
        }).start();
    }

    private ProgressDialog busy(String msg) {
        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage(msg);
        pd.setCancelable(false);
        pd.show();
        return pd;
    }

    private void done(final ProgressDialog pd, final String msg) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                try { pd.dismiss(); } catch (Exception ignored) {}
                Toast.makeText(VaultActivity.this, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void startImport() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(i, REQ_IMPORT);
        } catch (Exception e) {
            Toast.makeText(this, "مش لاقي تطبيق استوديو", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_IMPORT || res != RESULT_OK || data == null) return;
        final List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                uris.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;
        final ProgressDialog pd = busy("بيتنقل للخزنة...");
        new Thread(new Runnable() {
            @Override public void run() {
                int ok = 0;
                for (Uri u : uris) {
                    try {
                        store.add(u);
                        ok++;
                    } catch (Throwable ignored) {
                    }
                }
                final int count = ok;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Exception ignored) {}
                        refresh();
                        Toast.makeText(VaultActivity.this,
                                count == 0 ? "معرفتش أضيف الملفات"
                                        : "اتضاف " + count + " ملف للخزنة",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void showMenu() {
        String[] options = {"تغيير الكود السري", "قفل الخزنة"};
        new AlertDialog.Builder(this)
                .setItems(options, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (which == 0) changeCode();
                        else {
                            store.lock();
                            finish();
                        }
                    }
                })
                .show();
    }

    private void changeCode() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int p = Ui.dp(this, 20);
        box.setPadding(p, p, p, 0);
        final EditText oldE = new EditText(this);
        oldE.setHint("الكود القديم");
        oldE.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        box.addView(oldE);
        final EditText newE = new EditText(this);
        newE.setHint("الكود الجديد");
        newE.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        box.addView(newE);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("تغيير الكود")
                .setView(box)
                .setPositiveButton("حفظ", null)
                .setNegativeButton("إلغاء", null)
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String oldCode = oldE.getText().toString().trim();
                        String newCode = newE.getText().toString().trim();
                        SecretKey check = prefs.unwrap(oldCode);
                        if (check == null) {
                            Toast.makeText(VaultActivity.this, "الكود القديم غلط", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (newCode.length() < 4) {
                            Toast.makeText(VaultActivity.this, "الكود الجديد ٤ أرقام على الأقل", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        try {
                            prefs.changeCode(store.key(), newCode);
                            dialog.dismiss();
                            Toast.makeText(VaultActivity.this, "اتغير الكود", Toast.LENGTH_SHORT).show();
                        } catch (Exception e) {
                            Toast.makeText(VaultActivity.this, "حصلت مشكلة", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        });
        dialog.show();
    }

    private void pickApp() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = pm.queryIntentActivities(main, 0);
        final List<String> pkgs = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        List<String> already = store.pinnedApps();
        for (ResolveInfo ri : found) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (getPackageName().equals(pkg) || already.contains(pkg) || pkgs.contains(pkg)) continue;
            pkgs.add(pkg);
            labels.add(String.valueOf(ri.loadLabel(pm)));
        }
        if (pkgs.isEmpty()) {
            Toast.makeText(this, "مفيش تطبيقات تضيفها", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] items = labels.toArray(new String[0]);
        Integer[] order = new Integer[items.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        final List<Integer> idx = new ArrayList<>();
        Collections.addAll(idx, order);
        Collections.sort(idx, new Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) {
                return items[a].compareToIgnoreCase(items[b]);
            }
        });
        String[] sorted = new String[items.length];
        for (int i = 0; i < idx.size(); i++) sorted[i] = items[idx.get(i)];
        new AlertDialog.Builder(this)
                .setTitle("اختار تطبيق")
                .setItems(sorted, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        store.pin(pkgs.get(idx.get(which)));
                        refresh();
                    }
                })
                .show();
    }

    private void launch(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            Toast.makeText(this, "التطبيق مش متاح", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "معرفتش أفتح التطبيق", Toast.LENGTH_SHORT).show();
        }
    }

    // ---------- adapters ----------

    private class MediaAdapter extends BaseAdapter {
        private final String kind;
        private final List<VaultStore.Item> items;

        MediaAdapter(String kind) {
            this.kind = kind;
            this.items = store.list(kind);
        }

        VaultStore.Item itemAt(int pos) {
            return items.get(pos);
        }

        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int p) { return items.get(p); }
        @Override public long getItemId(int p) { return p; }

        @Override
        public View getView(int pos, View reuse, ViewGroup parent) {
            FrameLayout cell = new FrameLayout(VaultActivity.this);
            cell.setLayoutParams(new AbsListView.LayoutParams(cellSize, cellSize));
            ImageView iv = new ImageView(VaultActivity.this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.round(Ui.CARD, Ui.dp(VaultActivity.this, 10)));
            iv.setClipToOutline(true);
            cell.addView(iv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            VaultStore.Item it = items.get(pos);
            Bitmap bmp = store.thumb(it.id);
            if (bmp != null) iv.setImageBitmap(bmp);

            if ("video".equals(it.kind)) {
                TextView badge = new TextView(VaultActivity.this);
                badge.setText("▶ " + mmss(it.dur));
                badge.setTextColor(0xFFFFFFFF);
                badge.setTextSize(11);
                badge.setPadding(Ui.dp(VaultActivity.this, 6), Ui.dp(VaultActivity.this, 2),
                        Ui.dp(VaultActivity.this, 6), Ui.dp(VaultActivity.this, 2));
                badge.setBackground(Ui.round(0x99000000, Ui.dp(VaultActivity.this, 8)));
                FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.gravity = Gravity.BOTTOM | Gravity.START;
                blp.setMargins(Ui.dp(VaultActivity.this, 6), 0, 0, Ui.dp(VaultActivity.this, 6));
                cell.addView(badge, blp);
            }
            return cell;
        }
    }

    private class AppsAdapter extends BaseAdapter {
        private final List<String> pkgs = store.pinnedApps();
        private final PackageManager pm = getPackageManager();

        String pkgAt(int pos) {
            return pkgs.get(pos);
        }

        @Override public int getCount() { return pkgs.size() + 1; }
        @Override public Object getItem(int p) { return p < pkgs.size() ? pkgs.get(p) : null; }
        @Override public long getItemId(int p) { return p; }

        @Override
        public View getView(int pos, View reuse, ViewGroup parent) {
            LinearLayout cell = new LinearLayout(VaultActivity.this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setLayoutParams(new AbsListView.LayoutParams(cellSize, cellSize));

            ImageView icon = new ImageView(VaultActivity.this);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    Ui.dp(VaultActivity.this, 52), Ui.dp(VaultActivity.this, 52));
            cell.addView(icon, ilp);

            TextView name = new TextView(VaultActivity.this);
            name.setTextSize(11);
            name.setTextColor(Ui.TEXT_DIM);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = Ui.dp(VaultActivity.this, 6);
            cell.addView(name, tlp);

            if (pos == pkgs.size()) {
                TextView plus = new TextView(VaultActivity.this);
                plus.setText("+");
                plus.setTextSize(26);
                plus.setTextColor(Ui.TEXT_DIM);
                plus.setGravity(Gravity.CENTER);
                plus.setBackground(Ui.round(0xFF26272E, Ui.dp(VaultActivity.this, 14)));
                cell.removeView(icon);
                cell.addView(plus, 0, ilp);
                name.setText("إضافة");
            } else {
                String pkg = pkgs.get(pos);
                try {
                    icon.setImageDrawable(pm.getApplicationIcon(pkg));
                    name.setText(String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0))));
                } catch (Exception e) {
                    name.setText(pkg);
                }
            }
            return cell;
        }
    }

    private static String mmss(long ms) {
        if (ms <= 0) return "";
        long total = ms / 1000;
        long m = total / 60;
        long s = total % 60;
        return String.format(java.util.Locale.US, "%d:%02d", m, s);
    }
}
