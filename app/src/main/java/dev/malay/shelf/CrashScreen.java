package dev.malay.shelf;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;

/** A launcher that crashes restarts at once. This keeps the stack trace and shows it instead of looping. */
final class CrashScreen {
    private CrashScreen() {}

    /** Write any uncaught exception to {@code f} before the process dies. */
    static void record(File f) {
        Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            save(f, e);
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    static void save(File f, Throwable e) {
        try (FileWriter w = new FileWriter(f)) {
            w.write(android.util.Log.getStackTraceString(e));
        } catch (Throwable writeFailed) {
        }
    }

    static void show(Activity a, File f) {
        String text;
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            StringBuilder sb = new StringBuilder();
            for (String line; (line = r.readLine()) != null; ) sb.append(line).append('\n');
            text = sb.toString();
        } catch (Throwable readFailed) {
            text = "(could not read crash file)";
        }
        String report = text;
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Color.rgb(20, 20, 24));
        col.setPadding(U.dp(a, 16), U.dp(a, 48), U.dp(a, 16), U.dp(a, 24));
        TextView head = new TextView(a);
        head.setText(R.string.crashed);
        head.setTextColor(Color.WHITE);
        head.setTextSize(16);
        col.addView(head);
        ScrollView sv = new ScrollView(a);
        TextView tv = new TextView(a);
        tv.setText(report);
        tv.setTextColor(Color.rgb(255, 180, 160));
        tv.setTextSize(11);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        sv.addView(tv);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout row = new LinearLayout(a);
        Button copy = new Button(a);
        copy.setText(R.string.copy);
        copy.setOnClickListener(v -> {
            a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("crash", report));
            Toast.makeText(a, "Copied", Toast.LENGTH_SHORT).show();
        });
        Button retry = new Button(a);
        retry.setText(R.string.try_again);
        retry.setOnClickListener(v -> {
            f.delete();
            a.recreate();
        });
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(retry, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(row);
        a.setContentView(col);
    }
}
