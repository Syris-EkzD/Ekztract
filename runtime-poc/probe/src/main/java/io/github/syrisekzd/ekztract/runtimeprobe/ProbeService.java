package io.github.syrisekzd.ekztract.runtimeprobe;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import android.os.RemoteException;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** A test-only, private process. Fixed synthetic commands; no URL or path input. */
public final class ProbeService extends Service {
    static final int PROBE = 1, HOLD = 2, CANCEL = 3;
    static final int RESULT = 10, PROGRESS = 11, ERROR = 12;
    static final String PARTIAL = "runtime-probe.partial";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private int active = 0;
    private final Messenger endpoint = new Messenger(new Handler(Looper.getMainLooper(), this::handle));

    @Override public IBinder onBind(Intent intent) { return endpoint.getBinder(); }

    private boolean handle(Message msg) {
        int id = msg.arg1;
        int command = msg.what;
        Messenger reply = msg.replyTo;
        if (id <= 0 || reply == null) return true;
        if (command == CANCEL) {
            // Only terminate this disposable worker, never the app/test process.
            if (active == id) Process.killProcess(Process.myPid());
            return true;
        }
        if (active != 0 || (command != PROBE && command != HOLD)) {
            send(reply, ERROR, id, "busy or invalid command");
            return true;
        }
        active = id;
        executor.execute(() -> {
            String result;
            int status = RESULT;
            try {
                if (!Python.isStarted()) Python.start(new AndroidPlatform(getApplicationContext()));
                var module = Python.getInstance().getModule("runtime_probe");
                if (command == HOLD) {
                    try (FileOutputStream out = new FileOutputStream(new File(getCacheDir(), PARTIAL))) {
                        out.write("synthetic partial".getBytes(StandardCharsets.UTF_8));
                    }
                    send(reply, PROGRESS, id, "partial created");
                }
                result = module.callAttr(command == PROBE ? "probe" : "hold").toString();
                if (result.length() > 4096) throw new IllegalStateException("oversized reply");
            } catch (Exception | LinkageError error) {
                status = ERROR;
                result = "probe failed: " + error.getClass().getSimpleName();
            }
            int finalStatus = status;
            String finalResult = result;
            main.post(() -> {
                if (active == id) {
                    active = 0;
                    send(reply, finalStatus, id, finalResult);
                }
            });
        });
        return true;
    }

    private static void send(Messenger reply, int what, int id, String text) {
        Message message = Message.obtain(null, what, id, Process.myPid());
        Bundle payload = new Bundle();
        payload.putString("text", text);
        message.setData(payload);
        try { reply.send(message); } catch (RemoteException ignored) {
            // The test client is gone. HOLD remains time-bounded.
        }
    }

    @Override public void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
