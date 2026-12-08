package com.nijatva.hub;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.nijatva.hub.contract.HubClient;
import com.nijatva.hub.contract.HubContract;

import java.util.List;

/**
 * The Nijatva screen: one search box over everything the suite chose to publish.
 *
 * <p>Framework views only — no AppCompat, no Compose — so this app stays the same
 * weight as the rest of the suite.
 */
public class MainActivity extends Activity {

    private static final long DEBOUNCE_MS = 180;

    private HubClient hub;
    private EditText search;
    private LinearLayout results;
    private final android.os.Handler debounce = new android.os.Handler();
    private Runnable pending;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        hub = new HubClient(this);
        setContentView(buildUi());
    }

    private ScrollView buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(color("nj_bg", Color.BLACK));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Nijatva");
        title.setTextColor(color("nj_text", Color.WHITE));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText(statusLine());
        sub.setTextColor(color("nj_text_muted", Color.GRAY));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, dp(6), 0, dp(16));
        root.addView(sub);

        search = new EditText(this);
        search.setHint(getString(R.string.search_hint));
        search.setSingleLine(true);
        search.setTextColor(color("nj_text", Color.WHITE));
        search.setHintTextColor(color("nj_text_muted", Color.GRAY));
        search.setBackgroundColor(color("nj_surface", Color.DKGRAY));
        search.setPadding(dp(16), dp(12), dp(16), dp(12));
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        root.addView(search, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        results.setPadding(0, dp(12), 0, 0);
        root.addView(results);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                if (pending != null) debounce.removeCallbacks(pending);
                pending = () -> runSearch(s.toString());
                debounce.postDelayed(pending, DEBOUNCE_MS);
            }
        });

        scroll.addView(root);
        return scroll;
    }

    private String statusLine() {
        if (!hub.isAvailable()) return "Hub not available";
        HubClient.Handshake h = hub.handshake();
        if (!h.compatible) return "Contract mismatch (hub " + h.contractVersion + ")";
        int indexed = countIndexed();
        return "Contract v" + h.contractVersion + " · " + indexed + " items indexed";
    }

    private int countIndexed() {
        Cursor c = null;
        try {
            c = getContentResolver().query(
                    Uri.parse("content://" + HubContract.AUTHORITY + "/search?q="),
                    null, null, null, null);
            return c == null ? 0 : c.getCount();
        } catch (Exception e) {
            return 0;
        } finally {
            if (c != null) c.close();
        }
    }

    private void runSearch(String q) {
        results.removeAllViews();
        if (q == null || q.trim().isEmpty()) return;

        List<HubClient.Hit> hits = hub.search(q, 20);
        if (hits.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(getString(R.string.empty_title) + "\n" + getString(R.string.empty_hint));
            empty.setTextColor(color("nj_text_muted", Color.GRAY));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(40), 0, 0);
            results.addView(empty);
            return;
        }
        for (HubClient.Hit h : hits) {
            results.addView(row(h));
        }
    }

    private LinearLayout row(HubClient.Hit h) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(color("nj_surface", Color.DKGRAY));
        int pad = dp(16);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);

        TextView title = new TextView(this);
        title.setText(h.title);
        title.setTextColor(color("nj_text", Color.WHITE));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        card.addView(title);

        TextView meta = new TextView(this);
        meta.setText(h.app.replace("com.nijatva.", "") + (h.type.isEmpty() ? "" : " · " + h.type));
        meta.setTextColor(color("nj_accent", Color.LTGRAY));
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        card.addView(meta);

        if (!h.snippet.isEmpty()) {
            TextView snip = new TextView(this);
            snip.setText(h.snippet);
            snip.setTextColor(color("nj_text_muted", Color.GRAY));
            snip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            snip.setPadding(0, dp(4), 0, 0);
            card.addView(snip);
        }

        card.setOnClickListener(v -> {
            if (h.uri == null || h.uri.isEmpty()) return;
            try {
                Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(h.uri));
                startActivity(open);
            } catch (Exception ignored) {
                // no app can open it: staying put is the correct fallback
            }
        });
        return card;
    }

    private int color(String name, int fallback) {
        int id = getResources().getIdentifier(name, "color", getPackageName());
        return id == 0 ? fallback : getResources().getColor(id);
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    @Override
    protected void onDestroy() {
        if (pending != null) debounce.removeCallbacks(pending);
        super.onDestroy();
    }
}
