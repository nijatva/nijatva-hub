package com.nijatva.hub;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;

import com.nijatva.hub.contract.HubContract;
import com.nijatva.hub.contract.HubResult;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The hub's work queue. Bound service + Messenger, not AIDL: the work is serialised
 * anyway (one OCR at a time on a phone is enough), and Messenger avoids hand-written
 * thread-safety in a Stub.
 *
 * <p>OCR and transcription are never run inside a {@code ContentProvider.call()} — that
 * would block the caller's binder thread for seconds. A caller submits a job, gets an
 * id, and reads the result when it is ready.
 */
public abstract class HubService extends Service {

    public static final String ACTION = "com.nijatva.hub.SERVICE";

    private final AtomicInteger nextJob = new AtomicInteger(1);
    private final Map<Integer, HubResult> finished = new HashMap<>();

    private HandlerThread thread;
    private Handler worker;
    private Messenger messenger;

    @Override
    public void onCreate() {
        super.onCreate();
        thread = new HandlerThread("hub-worker");
        thread.start();
        worker = new Handler(thread.getLooper());
        messenger = new Messenger(new Incoming(worker));
    }

    @Override
    public IBinder onBind(Intent intent) {
        return messenger.getBinder();
    }

    @Override
    public void onDestroy() {
        if (thread != null) thread.quitSafely();
        super.onDestroy();
    }

    private final class Incoming extends Handler {
        Incoming(Handler looper) { super(looper.getLooper()); }

        @Override
        public void handleMessage(Message msg) {
            Bundle in = msg.getData();
            String method = in == null ? null : in.getString("method");
            String arg = in == null ? null : in.getString("arg");
            Messenger reply = msg.replyTo;
            HubResult r;
            try {
                r = dispatch(method, arg, in);
            } catch (Exception e) {
                r = HubResult.fail(HubContract.Error.REMOTE_FAILURE, e.getClass().getSimpleName());
            }
            if (reply != null) {
                Message out = Message.obtain(null, msg.what);
                out.setData(r.toBundle());
                try {
                    reply.send(out);
                } catch (RemoteException ignored) {
                    // caller went away
                }
            }
        }
    }

    /** Submit returns immediately with a job id; the work runs on the worker thread. */
    private HubResult dispatch(String method, String arg, Bundle extras) {
        if (HubContract.Method.SUBMIT.equals(method)) {
            final int id = nextJob.getAndIncrement();
            final String job = extras == null ? null : extras.getString("job");
            worker.post(() -> {
                HubResult r = run(job, arg, extras);
                synchronized (finished) {
                    finished.put(id, r);
                    if (finished.size() > 32) finished.remove(finished.keySet().iterator().next());
                }
            });
            Bundle b = new Bundle();
            b.putInt(HubContract.Key.JOB_ID, id);
            return HubResult.ok(b);
        }
        if (HubContract.Method.RESULT.equals(method)) {
            int id;
            try {
                id = Integer.parseInt(arg);
            } catch (Exception e) {
                return HubResult.fail(HubContract.Error.BAD_ARGUMENT, "job id");
            }
            synchronized (finished) {
                HubResult r = finished.get(id);
                return r == null ? HubResult.fail(HubContract.Error.JOB_NOT_FOUND, "job " + id) : r;
            }
        }
        return run(method, arg, extras);
    }

    /** Do the actual work. Runs on the worker thread for submitted jobs. */
    protected abstract HubResult run(String method, String arg, Bundle extras);
}
