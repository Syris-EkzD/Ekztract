package io.github.syrisekzd.ekztract.runtimeprobe;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import android.media.MediaMetadataRetriever;
import android.util.Log;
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
            send(command, id, null);
        }
        void send(int command, int id, String url) throws Exception {
            Message m = Message.obtain(null, command, id, 0);
            if (url != null) m.getData().putString("url", url);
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

    @Test public void authorizedProviderVideo() throws Exception {
        String url = InstrumentationRegistry.getArguments().getString("providerUrl");
        String provider = InstrumentationRegistry.getArguments().getString("provider");
        assumeTrue("No explicit local authorized fixture", url != null && provider != null);
        assertTrue(java.util.Arrays.asList("facebook", "instagram", "tiktok", "x").contains(provider));
        File output = new File(context.getCacheDir(), "provider-probe-1000");
        assertFalse("Stale private probe directory; inspect before retry", output.exists());
        boolean safeToClean = false;
        try (Bound worker = new Bound()) {
            worker.connect();
            worker.send(ProbeService.PROVIDER, 1000, url);
            Message m = replies.poll(135, TimeUnit.SECONDS);
            if (m == null) {
                // The watchdog may already have killed the process.
                if (worker.dead.getCount() != 0) {
                    try { worker.send(ProbeService.CANCEL, 1000); }
                    catch (android.os.RemoteException ignored) { }
                }
                safeToClean = worker.dead.await(10, TimeUnit.SECONDS);
                fail("Provider probe timed out or worker died; cleanup safe=" + safeToClean);
            }
            assertEquals(1000, m.arg1);
            assertNotEquals(Process.myPid(), m.arg2);
            safeToClean = true; // Terminal reply is sent only after worker work exits.
            assertEquals(m.getData().getString("text"), ProbeService.RESULT, m.what);
            JSONObject result = new JSONObject(m.getData().getString("text"));
            assertTrue("provider check: " + result.optString("stage") + "/" + result.optString("error")
                    + " eligible=" + result.optInt("eligible_count", -1), result.optBoolean("ok", false));
            assertEquals(provider, result.getString("provider"));
            File[] files = output.listFiles();
            assertNotNull(files);
            assertEquals(1, files.length);
            File video = files[0];
            assertTrue(video.isFile() && video.length() > 0 && video.length() <= 100_000_000L);
            assertFalse(video.getName().endsWith(".part"));
            try (MediaMetadataRetriever retriever = new MediaMetadataRetriever()) {
                retriever.setDataSource(video.getAbsolutePath());
                assertEquals("yes", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO));
                assertEquals("yes", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO));
                assertTrue(Long.parseLong(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)) > 0);
            }
            Log.i("EkztractRuntimeProbe", "provider=" + provider + " bytes=" + video.length()
                    + " eligible=" + result.getInt("eligible_count")
                    + " knownCombined=" + result.getInt("combined_count")
                    + " openssl=" + result.getString("openssl") + " ca_count=" + result.getInt("ca_count"));
        } finally {
            if (safeToClean && output.isDirectory()) {
                File[] files = output.listFiles();
                if (files != null) for (File file : files) assertTrue(file.isFile() && file.delete());
                assertTrue(output.delete());
            }
        }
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
