# Nijatva Hub

The local hub: one ContentProvider and one bound service that let Nijatva apps search each
other and share expensive work — with **no network, no cloud, no port**.

```
com.nijatva.hub · minSdk 26 · targetSdk 35 · no INTERNET permission
```

## Modules

| Module | What | Who uses it |
|---|---|---|
| `:contract` | `HubContract`, `HubResult`, `HubClient` — framework-only | every Nijatva app |
| `:hub` | `HubProvider`, `HubService`, `HubDatabase`, `SearchIndexer` | this app only |
| `:app` | the screen, plus `HubProviderImpl` / `HubServiceImpl` | this app only |

## Why a ContentProvider and not a localhost server

A TCP port on `127.0.0.1` is not covered by Android's permission model — any app on the phone
could read it. A provider guarded by a **signature permission** can only be reached by apps
signed with the same key. That is the whole reason for this shape.

## The contract

```
content://com.nijatva.hub/search?q=invoice&limit=20   → app, title, snippet, uri, score, type
content://com.nijatva.hub/apps                        → package, label, version, capabilities, network
content://com.nijatva.hub/media?type=image            → uri, mime, size, taken, app
```

`call()` methods: `ping` (version handshake), `submit` / `result` (async jobs), `ocr`,
`transcribe`, `thumbnail`, `hash`.

Every reply is a `HubResult` — `ok`, an error code, a message, and data. **Never null**, so a
caller can tell "not installed" from "crashed".

## Data ownership

| Data | Owner |
|---|---|
| notes, documents, photos | the app that made them |
| search index (title, snippet, uri) | the hub |
| OCR / thumbnail results | the hub, last 32 jobs |

The hub never holds the original content. It holds the line each app chose to publish.

## Security

Three locks, because each covers a different mistake:

1. **manifest** — `android:permission` on both the provider and the service
2. **code** — `enforceCallingPermission()`, which cannot pass on the hub's own permission
3. **caller** — `Binder.getCallingUid()` resolved to a package, and the package must be `com.nijatva.*`

Plus: `grantUriPermissions="false"`, read-only (insert/update/delete throw), argument size limit.

## Build

```bash
gradle :app:assembleDebug
```

Gradle 8.9+, JDK 17, Android SDK 35. CI runs assemble + lint on every push.

## Publishing (v0.2.0)

Apps push what they want searchable, five lines of code:

```java
HubClient hub = new HubClient(context);
hub.publish("note", title, excerpt, "nijatva://notes/42", modifiedAt);
hub.remove("nijatva://notes/42");
```

The hub resolves the caller's package from its UID (so an app cannot publish as another
app), caps title at 500 and snippet at 1000 characters, and stops at **500 items per app**
with `QUOTA`. See `docs/INTEGRATING.md`.

## Status — v0.2.0

| Works | Not yet |
|---|---|
| search index (SQLite + FTS4) | OCR, transcribe, thumbnail (`NOT_SUPPORTED` is returned honestly) |
| **publish / remove from any app** | media index (returns an empty, well-formed cursor) |
| per-app quota (500 items) | — |
| `ping` handshake | — |
| app inventory | — |

## What an app must do to publish

```java
SearchIndexer.upsert(pkg, type, title, snippet, uri, modifiedAt);   // inside the hub
```

Callers only need the client:

```java
HubClient hub = new HubClient(this);
if (hub.isAvailable()) {
    for (HubClient.Hit h : hub.search("invoice", 20)) { /* ... */ }
}
```

When the hub is missing: `isAvailable()` is false, `search()` returns an empty list, `call()`
returns `HUB_MISSING`. The app falls back and never crashes.

## Not verified

Written without an Android SDK. First build will tell on: `HubProviderImpl` / `HubServiceImpl`
names matching the manifest, the `<queries>` list, and the `api(project(":contract"))` wiring.

## Licence

Nijatva is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of
the License, or (at your option) any later version.

It is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even
the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
[LICENSE](LICENSE) file for the full text.
