package com.nijatva.hub.contract;

import android.os.Bundle;

/**
 * What every hub call returns. Never null: a caller that gets null cannot tell
 * "the hub is not installed" from "the hub crashed", and ends up guessing.
 */
public final class HubResult {

    public final boolean ok;
    public final int error;
    public final String message;
    public final Bundle data;

    private HubResult(boolean ok, int error, String message, Bundle data) {
        this.ok = ok;
        this.error = error;
        this.message = message;
        this.data = data == null ? new Bundle() : data;
    }

    public static HubResult ok(Bundle data) {
        return new HubResult(true, HubContract.Error.NONE, "", data);
    }

    public static HubResult fail(int error, String message) {
        return new HubResult(false, error, message == null ? "" : message, null);
    }

    public static HubResult from(Bundle b) {
        if (b == null) return fail(HubContract.Error.REMOTE_FAILURE, "empty reply");
        boolean ok = b.getBoolean(HubContract.Key.OK, false);
        int code = b.getInt(HubContract.Key.ERROR, HubContract.Error.NONE);
        String msg = b.getString(HubContract.Key.MESSAGE, "");
        return ok ? ok(b) : fail(code == 0 ? HubContract.Error.REMOTE_FAILURE : code, msg);
    }

    public Bundle toBundle() {
        Bundle b = new Bundle();
        b.putBoolean(HubContract.Key.OK, ok);
        b.putInt(HubContract.Key.ERROR, error);
        b.putString(HubContract.Key.MESSAGE, message);
        if (ok) b.putAll(data);
        return b;
    }

    @Override
    public String toString() {
        return ok ? "ok" : "fail(" + error + ": " + message + ")";
    }
}
