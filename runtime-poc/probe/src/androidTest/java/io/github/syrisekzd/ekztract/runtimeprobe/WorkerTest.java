package io.github.syrisekzd.ekztract.runtimeprobe;

import static org.junit.Assert.*;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.Test;
import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** On-device only; no network. Instrumentation and production app have different IDs. */
public final class WorkerTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final LinkedBlockingQueue<Message> replies = new LinkedBlockingQueue<>();
    private final Messenger client = new Messenger(new Handler(Looper.getMainLooper(), msg -> {
        replies.offer(Message.obtain(msg));
        return true;
    }));

    private final class Bound implements AutoCloseable, ServiceConnection {
        final CountDownLatch ready = new CountDownLatch(1);
        final CountDownLatch dead = new CountDownLatch(1);
        IBinder binder;
        boolean bound;
        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            binder = service;
            ready.countDown();
        }
        @Override public void onServiceDisconnected(ComponentName name) { }
        void connect() throws Exception {
            bound = context.bindService(new Intent(context, ProbeService.class), this, Context.BIND_AUTO_CREATE);
            assertTrue(bound);
            assertTrue("worker bind timeout", ready.await(30, TimeUnit.SECONDS));
            binder.linkToDeath(dead::countDown, 0);
        }
        void send(int command, int id) throws Exception {
            Message m = Message.obtain(null, command, id, 0);
            m.replyTo = client;
            new Messenger(binder).send(m);
        }
        @Override public void close() {
            if (bound) { context.unbindService(this); bound = false; }
        }
    }

    private Message receive(int type, int id) throws Exception {
        Message m = replies.poll(45, TimeUnit.SECONDS);
        assertNotNull("worker reply timeout", m);
        assertEquals(m.getData().getString("text"), type, m.what);
        assertEquals(id, m.arg1);
        assertNotEquals(Process.myPid(), m.arg2);
        return m;
    }

    @Test public void initializeCancelAndRecover() throws Exception {
        File partial = new File(context.getCacheDir(), ProbeService.PARTIAL);
        if (partial.exists()) assertTrue(partial.delete());
        try {
            try (Bound worker = new Bound()) {
                worker.connect();
                worker.send(ProbeService.PROBE, 1);
                JSONObject data = new JSONObject(receive(ProbeService.RESULT, 1).getData().getString("text"));
                assertTrue(data.getString("python").startsWith("3.13."));
                assertEquals("2026.11.23", data.getString("yt_dlp"));
                assertFalse(data.getString("openssl").isEmpty());
                assertEquals("synthetic", data.getJSONObject("metadata").getString("id"));
                worker.send(ProbeService.HOLD, 2);
                receive(ProbeService.PROGRESS, 2);
                assertTrue(partial.isFile());
                worker.send(ProbeService.CANCEL, 2);
                assertTrue("worker did not die", worker.dead.await(10, TimeUnit.SECONDS));
                // Cleanup must happen after death, by the surviving client.
                assertTrue(partial.delete());
            }
            try (Bound successor = new Bound()) {
                successor.connect();
                successor.send(ProbeService.PROBE, 3);
                receive(ProbeService.RESULT, 3);
                assertFalse(partial.exists());
            }
        } finally {
            // Only this test's fixed private fixture, never user files.
            if (partial.exists()) partial.delete();
        }
    }
}
