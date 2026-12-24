package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;

import com.liskovsoft.googlecommon.common.helpers.RetrofitOkHttpHelper;
import com.liskovsoft.sharedutils.mylogger.Log;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Date;
import java.util.Map;

import okhttp3.OkHttpClient;

/**
 * A section that still has nothing to show after a while: a request that gets no answer holds it for the 20 s of the read timeout,
 * the spinner all there is to see. What it waits for is noted, and the requests under way are given up, so the next try gets a
 * new connection.
 */
public final class SlowLoad {
    private static final String TAG = SlowLoad.class.getSimpleName();
    private static final String FILE_NAME = "slow-load.txt";
    private static final long MAX_FILE_BYTES = 200_000;

    private SlowLoad() {
    }

    /**
     * Where the threads that load stand, in the app's folder on the shared storage (files/slow-load.txt). No addresses, no account.
     */
    public static void note(Context context, String section, long waitedMs) {
        StringBuilder text = new StringBuilder();
        text.append(new Date()).append(' ').append(section).append(": nothing after ").append(waitedMs).append(" ms\n");

        for (Map.Entry<Thread, StackTraceElement[]> entry : Thread.getAllStackTraces().entrySet()) {
            StringBuilder trace = new StringBuilder();
            String ours = null;

            for (StackTraceElement element : entry.getValue()) {
                if (ours == null && element.getClassName().startsWith("com.liskovsoft.")) {
                    ours = element.toString();
                }

                trace.append("    ").append(element).append('\n');
            }

            if (ours != null && entry.getKey() != Thread.currentThread()) {
                Log.e(TAG, "%s %s at %s", entry.getKey().getName(), entry.getKey().getState(), ours);
                text.append("  ").append(entry.getKey().getName()).append(' ').append(entry.getKey().getState()).append('\n').append(trace);
            }
        }

        Log.e(TAG, section + ": nothing after " + waitedMs + " ms");
        new Thread(() -> write(context, text.toString()), TAG).start();
    }

    /**
     * Every request under way is given up and the idle connections go, then the task runs on the main thread. All of them, not only the
     * section's: at a start it waits for the app info, which another thread gets under a lock.
     */
    public static void dropRequests(Runnable then) {
        new Thread(() -> {
            try {
                OkHttpClient client = RetrofitOkHttpHelper.INSTANCE.getClient();
                client.dispatcher().cancelAll();
                client.connectionPool().evictAll();
            } catch (RuntimeException e) {
                Log.e(TAG, "Can't drop the requests: %s", e.getMessage());
            }

            Utils.post(then);
        }, TAG).start();
    }

    private static void write(Context context, String text) {
        File dir = context.getExternalFilesDir(null);

        if (dir == null) {
            return;
        }

        File file = new File(dir, FILE_NAME);

        try (FileWriter writer = new FileWriter(file, file.length() < MAX_FILE_BYTES)) {
            writer.write(text);
        } catch (IOException e) {
            Log.e(TAG, "Can't write the note: %s", e.getMessage());
        }
    }
}
