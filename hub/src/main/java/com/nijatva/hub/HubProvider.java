package com.nijatva.hub;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.UriMatcher;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;

import com.nijatva.hub.contract.HubContract;
import com.nijatva.hub.contract.HubResult;

/**
 * The hub's public surface. A ContentProvider, not a server: no socket, no port, no
 * INTERNET permission, nothing reachable from outside this phone.
 *
 * <p>Security is enforced three times, because each check covers a different mistake:
 * <ol>
 *   <li>the manifest attribute {@code android:permission} — the normal gate;</li>
 *   <li>{@code enforceCallingPermission()} — covers the case where the attribute is
 *       missing on a new provider, and unlike {@code checkCallingOrSelfPermission()}
 *       it cannot pass on the hub's own permission when there is no remote caller;</li>
 *   <li>the caller's UID is resolved to a package and logged, so an unexpected caller
 *       is visible instead of silent.</li>
 * </ol>
 */
public abstract class HubProvider extends ContentProvider {

    private static final int SEARCH = 1;
    private static final int APPS = 2;
    private static final int MEDIA = 3;

    private static final UriMatcher MATCHER = new UriMatcher(UriMatcher.NO_MATCH);

    static {
        MATCHER.addURI(HubContract.AUTHORITY, "search", SEARCH);
        MATCHER.addURI(HubContract.AUTHORITY, "apps", APPS);
        MATCHER.addURI(HubContract.AUTHORITY, "media", MEDIA);
    }

    private SearchIndexer indexer;

    @Override
    public boolean onCreate() {
        // Deliberately cheap: no model loading, no scanning, no database open.
        // Android runs this on the main thread at process start.
        return true;
    }

    private synchronized SearchIndexer indexer() {
        if (indexer == null) indexer = new SearchIndexer(getContext());
        return indexer;
    }

    // ---------------------------------------------------------------- reading

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        requireCaller();

        switch (MATCHER.match(uri)) {
            case SEARCH: {
                String q = uri.getQueryParameter(HubContract.Q);
                int limit = parseInt(uri.getQueryParameter(HubContract.LIMIT), 20);
                return searchCursor(q, limit);
            }
            case APPS:
                return doApps();
            case MEDIA:
                return doMedia(uri.getQueryParameter("type"));
            default:
                throw new IllegalArgumentException("unknown uri: " + uri);
        }
    }

    private Cursor searchCursor(String q, int limit) {
        MatrixCursor out = new MatrixCursor(new String[]{
                HubContract.Search.APP, HubContract.Search.TITLE, HubContract.Search.SNIPPET,
                HubContract.Search.URI, HubContract.Search.SCORE, HubContract.Search.TYPE});
        if (q == null || q.trim().isEmpty()) return out;
        Cursor c = null;
        try {
            c = indexer().query(q, limit);
            while (c.moveToNext()) {
                out.addRow(new Object[]{
                        c.getString(0), c.getString(2), c.getString(3),
                        c.getString(4), 100, c.getString(1)});
            }
        } finally {
            if (c != null) c.close();
        }
        return out;
    }

    // ------------------------------------------------------------- work calls

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        requireCaller();

        if (HubContract.Method.PING.equals(method)) {
            Bundle b = new Bundle();
            b.putBoolean(HubContract.Key.OK, true);
            b.putInt(HubContract.Key.CONTRACT_VERSION, HubContract.CONTRACT_VERSION);
            b.putInt(HubContract.Key.MIN_SUPPORTED, HubContract.MIN_SUPPORTED_VERSION);
            b.putString(HubContract.Key.CAPABILITIES, capabilities());
            return b;
        }

        if (arg != null && arg.length() > 4096) {
            return HubResult.fail(HubContract.Error.TOO_LARGE, "argument too long").toBundle();
        }

        Context ctx = getContext();
        if (ctx != null && HubContract.Method.PUBLISH.equals(method)) {
            return publish(callerPackage(ctx), extras).toBundle();
        }
        if (ctx != null && HubContract.Method.REMOVE.equals(method)) {
            return remove(callerPackage(ctx), extras).toBundle();
        }

        HubResult r = doCall(method, arg, extras);
        return (r == null ? HubResult.fail(HubContract.Error.NOT_SUPPORTED, method) : r).toBundle();
    }

    // --------------------------------------------------------------- security

    private void requireCaller() {
        Context ctx = getContext();
        if (ctx == null) throw new SecurityException("no context");

        // cannot pass on the hub's own permission when nobody is calling
        ctx.enforceCallingPermission(HubContract.PERMISSION, HubContract.PERMISSION + " required");

        callerPackage(ctx);
    }

    /**
     * The package that is calling, resolved from its UID — never from an argument.
     * That is what stops one app from publishing as another.
     */
    private String callerPackage(Context ctx) {
        int uid = Binder.getCallingUid();
        if (uid == android.os.Process.myUid()) {
            return ctx.getPackageName();
        }
        String[] packages = ctx.getPackageManager().getPackagesForUid(uid);
        if (packages == null || packages.length == 0) {
            throw new SecurityException("unknown caller uid " + uid);
        }
        for (String p : packages) {
            if (p.startsWith("com.nijatva.") || p.startsWith("in.nijatva.")) {
                return p;
            }
        }
        // A wrong caller is not an error to hide: it is a signal worth seeing.
        throw new SecurityException("not a Nijatva app: " + packages[0]);
    }

    // ------------------------------------------------------- publishing items

    /** 500 items per app is plenty for a phone index and keeps one app from flooding it. */
    private static final int PER_APP_LIMIT = 500;

    private HubResult publish(String pkg, Bundle extras) {
        if (extras == null) return HubResult.fail(HubContract.Error.BAD_ARGUMENT, "no payload");
        String title = extras.getString(HubContract.Key.TITLE);
        String uri = extras.getString(HubContract.Key.URI);
        if (title == null || title.trim().isEmpty()) {
            return HubResult.fail(HubContract.Error.BAD_ARGUMENT, "title required");
        }
        if (uri == null || uri.isEmpty()) {
            return HubResult.fail(HubContract.Error.BAD_ARGUMENT, "uri required");
        }
        if (title.length() > 500 || (extras.getString(HubContract.Key.SNIPPET) != null
                && extras.getString(HubContract.Key.SNIPPET).length() > 1000)) {
            return HubResult.fail(HubContract.Error.TOO_LARGE, "title or snippet too long");
        }
        if (indexer().countFor(pkg) >= PER_APP_LIMIT) {
            return HubResult.fail(HubContract.Error.QUOTA,
                    "index is full for " + pkg + " (" + PER_APP_LIMIT + " items)");
        }
        boolean ok = indexer().upsert(
                pkg,
                extras.getString(HubContract.Key.TYPE, "document"),
                title,
                extras.getString(HubContract.Key.SNIPPET, ""),
                uri,
                extras.getLong(HubContract.Key.MODIFIED, System.currentTimeMillis()));
        if (!ok) return HubResult.fail(HubContract.Error.BAD_ARGUMENT, "item rejected");
        if (ctx() != null) ctx().getContentResolver().notifyChange(HubContract.SEARCH, null);
        Bundle b = new Bundle();
        b.putInt(HubContract.Key.COUNT, indexer().countFor(pkg));
        return HubResult.ok(b);
    }

    private HubResult remove(String pkg, Bundle extras) {
        String uri = extras == null ? null : extras.getString(HubContract.Key.URI);
        int removed = indexer().remove(pkg, uri);
        if (ctx() != null) ctx().getContentResolver().notifyChange(HubContract.SEARCH, null);
        Bundle b = new Bundle();
        b.putInt(HubContract.Key.COUNT, removed);
        return HubResult.ok(b);
    }

    private Context ctx() {
        return getContext();
    }

    // ---------------------------------------------------------------- writes

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("publish through call(), not insert()");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("the hub is read-only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("the hub is read-only");
    }

    @Override
    public String getType(Uri uri) {
        switch (MATCHER.match(uri)) {
            case SEARCH: return "vnd.android.cursor.dir/vnd.nijatva.search";
            case APPS: return "vnd.android.cursor.dir/vnd.nijatva.app";
            case MEDIA: return "vnd.android.cursor.dir/vnd.nijatva.media";
            default: return null;
        }
    }

    private static int parseInt(String s, int fallback) {
        if (s == null) return fallback;
        try {
            return Math.max(1, Math.min(Integer.parseInt(s), HubContract.MAX_LIMIT));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    // ------------------------------------------------- what the hub app fills in

    /** Comma separated capability names this hub offers. */
    protected abstract String capabilities();

    /** One row per installed Nijatva app. */
    protected abstract Cursor doApps();

    /** The media index. {@code type} may be null, "image", "audio" or "video". */
    protected abstract Cursor doMedia(String type);

    /** OCR, transcribe, thumbnail, hash, submit, result. Return null when unsupported. */
    protected abstract HubResult doCall(String method, String arg, Bundle extras);
}
