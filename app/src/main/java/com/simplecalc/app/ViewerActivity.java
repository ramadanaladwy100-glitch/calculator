package com.simplecalc.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.io.File;

public class ViewerActivity extends Activity {
    private VaultStore store;
    private VaultStore.Item item;
    private File tmp;
    private FrameLayout stage;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = VaultStore.get(this);
        String id = getIntent().getStringExtra("id");
        item = id == null ? null : store.find(id);
        if (item == null || !store.isOpen()) {
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(build());
        load();
    }

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF000000);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setFitsSystemWindows(true);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));

        TextView close = new TextView(this);
        close.setText("×");
        close.setTextSize(26);
        close.setTextColor(Ui.TEXT);
        close.setGravity(Gravity.CENTER);
        close.setBackground(Ui.round(0xFF1E1F25, Ui.dp(this, 20)));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        bar.addView(close, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));

        TextView name = new TextView(this);
        name.setText(item.name);
        name.setTextColor(Ui.TEXT);
        name.setTextSize(14);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nlp.setMargins(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        bar.addView(name, nlp);
        root.addView(bar);

        stage = new FrameLayout(this);
        root.addView(stage, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 18));

        TextView export = new TextView(this);
        export.setText("تصدير للاستوديو");
        export.setTextColor(0xFF16130E);
        export.setTextSize(15);
        export.setGravity(Gravity.CENTER);
        export.setBackground(Ui.pressable(this, Ui.round(Ui.KEY_EQ, Ui.dp(this, 14))));
        export.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { export(); }
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1f);
        elp.setMargins(0, 0, Ui.dp(this, 8), 0);
        bottom.addView(export, elp);

        TextView delete = new TextView(this);
        delete.setText("حذف");
        delete.setTextColor(0xFFFF6B6B);
        delete.setTextSize(15);
        delete.setGravity(Gravity.CENTER);
        delete.setBackground(Ui.pressable(this, Ui.stroke(0xFF1E1F25, 0x55FF6B6B, Ui.dp(this, 14), 1)));
        delete.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmDelete(); }
        });
        bottom.addView(delete, new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 0.5f));
        root.addView(bottom);
        return root;
    }

    private void load() {
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("بيتفتح...");
        pd.setCancelable(false);
        pd.show();
        new Thread(new Runnable() {
            @Override public void run() {
                if ("video".equals(item.kind)) {
                    try {
                        tmp = new File(getCacheDir(), "play_" + item.id + ".tmp");
                        store.copyTo(item.id, tmp);
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                dismiss(pd);
                                playVideo(tmp);
                            }
                        });
                        return;
                    } catch (Throwable t) {
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                dismiss(pd);
                                Toast.makeText(ViewerActivity.this, "معرفتش أفتح الفيديو", Toast.LENGTH_SHORT).show();
                                finish();
                            }
                        });
                        return;
                    }
                }
                Bitmap bmp = null;
                try {
                    byte[] data = store.bytes(item.id);
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(data, 0, data.length, o);
                    int sample = 1;
                    int max = 1600;
                    while (o.outWidth / (sample * 2) >= max && o.outHeight / (sample * 2) >= max) sample *= 2;
                    BitmapFactory.Options o2 = new BitmapFactory.Options();
                    o2.inSampleSize = sample;
                    bmp = BitmapFactory.decodeByteArray(data, 0, data.length, o2);
                } catch (Throwable ignored) {
                }
                final Bitmap shown = bmp;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        dismiss(pd);
                        if (shown == null) {
                            Toast.makeText(ViewerActivity.this, "معرفتش أفتح الصورة", Toast.LENGTH_SHORT).show();
                            finish();
                            return;
                        }
                        ImageView iv = new ImageView(ViewerActivity.this);
                        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                        iv.setImageBitmap(shown);
                        stage.addView(iv, new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    }
                });
            }
        }).start();
    }

    private void dismiss(ProgressDialog pd) {
        try { pd.dismiss(); } catch (Exception ignored) {}
    }

    private void playVideo(File file) {
        VideoView vv = new VideoView(this);
        MediaController mc = new MediaController(this);
        vv.setMediaController(mc);
        mc.setAnchorView(vv);
        vv.setVideoPath(file.getAbsolutePath());
        stage.addView(vv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        vv.start();
    }

    private void export() {
        if (Build.VERSION.SDK_INT <= 28
                && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 78);
            Toast.makeText(this, "وافق على التخزين وبعدين جرب تاني", Toast.LENGTH_LONG).show();
            return;
        }
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("بيتصدر...");
        pd.setCancelable(false);
        pd.show();
        new Thread(new Runnable() {
            @Override public void run() {
                String msg;
                try {
                    store.export(item);
                    msg = "اتحفظ في الاستوديو";
                } catch (Throwable t) {
                    msg = "التصدير فشل";
                }
                final String finalMsg = msg;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        dismiss(pd);
                        Toast.makeText(ViewerActivity.this, finalMsg, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setMessage("هيتحذف خلاص ومش هيرجع. متأكد؟")
                .setPositiveButton("احذف", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        store.delete(item.id);
                        Toast.makeText(ViewerActivity.this, "اتحذف", Toast.LENGTH_SHORT).show();
                        finish();
                    }
                })
                .setNegativeButton("لأ", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (tmp != null) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }
}
