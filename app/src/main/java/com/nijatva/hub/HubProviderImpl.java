package com.nijatva.hub;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.os.Bundle;

import com.nijatva.hub.contract.HubContract;
import com.nijatva.hub.contract.HubResult;

import java.util.ArrayList;
import java.util.List;

/** The hub itself: it answers queries about what is installed, and forwards work. */
public class HubProviderImpl extends HubProvider {

    private static final String[] NIJATVA = {
            "com.nijatva.notes", "com.nijatva.files", "com.nijatva.gallery",
            "com.nijatva.photos", "com.nijatva.camera", "com.nijatva.launcher",
            "com.nijatva.contacts", "com.nijatva.messages", "com.nijatva.dialer",
            "com.nijatva.vault", "com.nijatva.recorder", "com.nijatva.music",
            "com.nijatva.video", "com.nijatva.translate", "com.nijatva.ai",
    };

    @Override
    protected String capabilities() {
        return HubContract.Capability.SEARCH + "," + HubContract.Capability.MEDIA;
    }

    @Override
    protected Cursor doApps() {
        MatrixCursor out = new MatrixCursor(new String[]{
                HubContract.App.PACKAGE, HubContract.App.LABEL, HubContract.App.VERSION,
                HubContract.App.CAPABILITIES, HubContract.App.NETWORK});
        Context ctx = getContext();
        if (ctx == null) return out;
        PackageManager pm = ctx.getPackageManager();
        for (String pkg : NIJATVA) {
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                String label = pm.getApplicationLabel(ai).toString();
                String version = pm.getPackageInfo(pkg, 0).versionName;
                String caps = "";
                Bundle meta = ai.metaData;
                if (meta != null) {
                    Object c = meta.get(HubContract.CAPABILITIES_META);
                    if (c != null) caps = String.valueOf(c);
                }
                out.addRow(new Object[]{pkg, label, version, caps, "none"});
            } catch (PackageManager.NameNotFoundException ignored) {
                // not installed: nothing to report
            }
        }
        return out;
    }

    @Override
    protected Cursor doMedia(String type) {
        // Release 1 has no media index of its own; apps publish media rows through
        // the same search_index, so this returns an empty, well-formed cursor.
        return new MatrixCursor(new String[]{
                HubContract.Media.URI, HubContract.Media.MIME, HubContract.Media.SIZE,
                HubContract.Media.TAKEN, HubContract.Media.APP});
    }

    @Override
    protected HubResult doCall(String method, String arg, Bundle extras) {
        return HubResult.fail(HubContract.Error.NOT_SUPPORTED,
                "release 1 answers search only: " + method);
    }
}
