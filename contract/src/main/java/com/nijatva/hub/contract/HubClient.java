package com.nijatva.hub.contract;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything a calling app needs. Every method answers even when the hub is absent,
 * so a missing sibling degrades the feature and never crashes the app.
 */
public final class HubClient {

    private static final long CACHE_MS = 30_000;

    private final Context context;
    private Boolean cachedAvailable;
    private long cachedAt;

    public HubClient(Context context) {
        this.context = context.getApplicationContext();
    }

    /** True when the hub is installed and this app holds the signature permission. */
    public boolean isAvailable() {
        long now = SystemClock.elapsedRealtime();
        if (cachedAvailable != null && now - cachedAt < CACHE_MS) return cachedAvailable;
        boolean ok;
        try {
            context.getPackageManager().getPackageInfo(HubContract.PACKAGE, 0);
            ok = context.checkCallingOrSelfPermission(HubContract.PERMISSION)
                    == PackageManager.PERMISSION_GRANTED;
        } catch (PackageManager.NameNotFoundException e) {
            ok = false;
        }
        cachedAvailable = ok;
        cachedAt = now;
        return ok;
    }

    /** Version handshake. Call once before using anything else. */
    public Handshake handshake() {
        if (!isAvailable()) {
            return new Handshake(false, HubContract.Error.HUB_MISSING, 0, 0, "");
        }
        HubResult r = call(HubContract.Method.PING, null, null);
        if (!r.ok) return new Handshake(false, r.error, 0, 0, r.message);
        int version = r.data.getInt(HubContract.Key.CONTRACT_VERSION, 0);
        int min = r.data.getInt(HubContract.Key.MIN_SUPPORTED, 0);
        boolean compatible = version >= HubContract.MIN_SUPPORTED_VERSION
                && min <= HubContract.CONTRACT_VERSION;
        return new Handshake(compatible,
                compatible ? HubContract.Error.NONE : HubContract.Error.VERSION_MISMATCH,
                version, min, "");
    }

    /** Unified search. Empty list when the hub is missing, incompatible or the query is blank. */
    public List<Hit> search(String query, int limit) {
        List<Hit> out = new ArrayList<>();
        if (query == null || query.trim().isEmpty() || !isAvailable()) return out;
        int capped = Math.max(1, Math.min(limit <= 0 ? 20 : limit, HubContract.MAX_LIMIT));
        Uri uri = HubContract.SEARCH.buildUpon()
                .appendQueryParameter(HubContract.Q, query.trim())
                .appendQueryParameter(HubContract.LIMIT, String.valueOf(capped))
                .build();
        Cursor c = null;
        try {
            c = context.getContentResolver().query(uri, null, null, null, null);
            if (c == null) return out;
            int iApp = c.getColumnIndex(HubContract.Search.APP);
            int iTitle = c.getColumnIndex(HubContract.Search.TITLE);
            int iSnip = c.getColumnIndex(HubContract.Search.SNIPPET);
            int iUri = c.getColumnIndex(HubContract.Search.URI);
            int iScore = c.getColumnIndex(HubContract.Search.SCORE);
            int iType = c.getColumnIndex(HubContract.Search.TYPE);
            while (c.moveToNext()) {
                Hit h = new Hit();
                h.app = iApp >= 0 ? c.getString(iApp) : "";
                h.title = iTitle >= 0 ? c.getString(iTitle) : "";
                h.snippet = iSnip >= 0 ? c.getString(iSnip) : "";
                h.uri = iUri >= 0 ? c.getString(iUri) : "";
                h.score = iScore >= 0 ? c.getInt(iScore) : 0;
                h.type = iType >= 0 ? c.getString(iType) : "";
                out.add(h);
            }
        } catch (SecurityException e) {
            // permission lost between the check and the query
        } catch (Exception ignored) {
            // a hub that misbehaves must not take the caller down with it
        } finally {
            if (c != null) c.close();
        }
        return out;
    }

    /**
     * Publish one searchable item. The hub records which app sent it from the calling
     * UID, so an app cannot publish as another app.
     */
    public HubResult publish(String type, String title, String snippet, String uri, long modifiedAt) {
        if (title == null || title.trim().isEmpty() || uri == null || uri.isEmpty()) {
            return HubResult.fail(HubContract.Error.BAD_ARGUMENT, "title and uri are required");
        }
        Bundle b = new Bundle();
        b.putString(HubContract.Key.TYPE, type == null ? "document" : type);
        b.putString(HubContract.Key.TITLE, title);
        b.putString(HubContract.Key.SNIPPET, snippet == null ? "" : snippet);
        b.putString(HubContract.Key.URI, uri);
        b.putLong(HubContract.Key.MODIFIED, modifiedAt);
        return call(HubContract.Method.PUBLISH, null, b);
    }

    /** Remove one item by uri, or everything this app published when uri is null. */
    public HubResult remove(String uri) {
        Bundle b = new Bundle();
        if (uri != null) b.putString(HubContract.Key.URI, uri);
        return call(HubContract.Method.REMOVE, null, b);
    }

    /** Never returns null. Check {@link HubResult#ok}. */
    public HubResult call(String method, String arg, Bundle extras) {
        if (!isAvailable()) return HubResult.fail(HubContract.Error.HUB_MISSING, "hub not installed");
        try {
            ContentResolver cr = context.getContentResolver();
            Bundle reply = cr.call(HubContract.BASE, method, arg, extras);
            return HubResult.from(reply);
        } catch (SecurityException e) {
            return HubResult.fail(HubContract.Error.PERMISSION, "permission denied");
        } catch (IllegalArgumentException e) {
            return HubResult.fail(HubContract.Error.BAD_ARGUMENT, e.getMessage());
        } catch (Exception e) {
            return HubResult.fail(HubContract.Error.REMOTE_FAILURE, e.getClass().getSimpleName());
        }
    }

    public static final class Hit {
        public String app;
        public String title;
        public String snippet;
        public String uri;
        public String type;
        public int score;
    }

    public static final class Handshake {
        public final boolean compatible;
        public final int error;
        public final int contractVersion;
        public final int minSupported;
        public final String message;

        Handshake(boolean compatible, int error, int contractVersion, int minSupported, String message) {
            this.compatible = compatible;
            this.error = error;
            this.contractVersion = contractVersion;
            this.minSupported = minSupported;
            this.message = message;
        }
    }
}
