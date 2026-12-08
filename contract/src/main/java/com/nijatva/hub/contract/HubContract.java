package com.nijatva.hub.contract;

import android.net.Uri;

/**
 * The IPC contract. Nothing else crosses an app boundary.
 *
 * <p>Two rules hold this together:
 * <ul>
 *   <li>an app owns its data; the hub owns only its index,</li>
 *   <li>every entry point needs {@link #PERMISSION}, a signature permission.</li>
 * </ul>
 */
public final class HubContract {

    /** Bumped when a column or a method changes meaning. */
    public static final int CONTRACT_VERSION = 2;
    /** The oldest contract this client can still talk to. */
    public static final int MIN_SUPPORTED_VERSION = 2;

    public static final String AUTHORITY = "com.nijatva.hub";
    public static final String PERMISSION = "com.nijatva.hub.permission.ACCESS_HUB";
    public static final String PACKAGE = "com.nijatva.hub";

    public static final Uri BASE = Uri.parse("content://" + AUTHORITY);
    public static final Uri SEARCH = BASE.buildUpon().appendPath("search").build();
    public static final Uri APPS = BASE.buildUpon().appendPath("apps").build();
    public static final Uri MEDIA = BASE.buildUpon().appendPath("media").build();

    /** Query parameters understood by {@link #SEARCH}. */
    public static final String Q = "q";
    public static final String LIMIT = "limit";
    public static final String DEFAULT_LIMIT = "20";
    public static final int MAX_LIMIT = 50;

    /** Columns of {@link #SEARCH}. */
    public static final class Search {
        public static final String APP = "app";
        public static final String TITLE = "title";
        public static final String SNIPPET = "snippet";
        public static final String URI = "uri";
        public static final String SCORE = "score";
        public static final String TYPE = "type";
        private Search() { }
    }

    /** Columns of {@link #APPS}. */
    public static final class App {
        public static final String PACKAGE = "package";
        public static final String LABEL = "label";
        public static final String VERSION = "version";
        public static final String CAPABILITIES = "capabilities";
        public static final String NETWORK = "network";
        private App() { }
    }

    /** Columns of {@link #MEDIA}. */
    public static final class Media {
        public static final String URI = "uri";
        public static final String MIME = "mime";
        public static final String SIZE = "size";
        public static final String TAKEN = "taken";
        public static final String APP = "app";
        private Media() { }
    }

    /** Declared by an app in its manifest, so the hub knows what it can ask for. */
    public static final String CAPABILITIES_META = "com.nijatva.CAPABILITIES";

    public static final class Capability {
        public static final String SEARCH = "search";
        public static final String MEDIA = "media";
        public static final String OCR = "ocr";
        public static final String TRANSCRIBE = "transcribe";
        public static final String THUMBNAIL = "thumbnail";
        public static final String HASH = "hash";
        private Capability() { }
    }

    /** Methods for {@code ContentResolver.call}. */
    public static final class Method {
        /** Returns {@link HubContract#CONTRACT_VERSION} and the capabilities. */
        public static final String PING = "ping";
        public static final String OCR = "ocr";
        public static final String TRANSCRIBE = "transcribe";
        public static final String THUMBNAIL = "thumbnail";
        public static final String HASH = "hash";
        /** Publishes one searchable item into the hub's index. */
        public static final String PUBLISH = "publish";
        /** Removes one item (uri given) or every item from this app (no uri). */
        public static final String REMOVE = "remove";
        /** Starts a job, returns a job id. For work that cannot finish in a call. */
        public static final String SUBMIT = "submit";
        /** Reads a finished job. */
        public static final String RESULT = "result";
        private Method() { }
    }

    /** Keys in the bundle every call returns. */
    public static final class Key {
        public static final String OK = "ok";
        public static final String ERROR = "error";
        public static final String MESSAGE = "message";
        public static final String CONTRACT_VERSION = "contractVersion";
        public static final String MIN_SUPPORTED = "minSupported";
        public static final String HUB_VERSION = "hubVersion";
        public static final String CAPABILITIES = "capabilities";
        public static final String JOB_ID = "jobId";
        /** Payload keys for {@link Method#PUBLISH}. */
        public static final String TITLE = "title";
        public static final String SNIPPET = "snippet";
        public static final String URI = "uri";
        public static final String TYPE = "type";
        public static final String MODIFIED = "modified";
        public static final String COUNT = "count";
        public static final String TEXT = "text";
        public static final String BYTES = "bytes";
        private Key() { }
    }

    /** Stable error codes, so a caller can act instead of guessing from a string. */
    public static final class Error {
        public static final int NONE = 0;
        public static final int HUB_MISSING = 1;
        public static final int VERSION_MISMATCH = 2;
        public static final int NOT_SUPPORTED = 3;
        public static final int PERMISSION = 4;
        public static final int BAD_ARGUMENT = 5;
        public static final int TOO_LARGE = 6;
        public static final int JOB_NOT_FOUND = 7;
        public static final int REMOTE_FAILURE = 8;
        public static final int TIMEOUT = 9;
        public static final int QUOTA = 10;
        private Error() { }
    }

    private HubContract() { }
}
