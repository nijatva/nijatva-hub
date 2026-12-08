# Publishing to the hub — what an app writes

Five lines. No dependency on the hub's code beyond `:contract`.

```java
HubClient hub = new HubClient(context);

// whenever a note is saved
hub.publish("note", note.title, note.excerpt, "nijatva://notes/" + note.id, note.modifiedAt);

// whenever a note is deleted
hub.remove("nijatva://notes/" + note.id);
```

That is the whole contract from the app's side. If the hub is not installed, `publish`
returns `HUB_MISSING` and nothing else happens — the app keeps working.

## What the hub does with it

1. Reads the calling UID with `Binder.getCallingUid()` and resolves it to a package, so an
   app cannot publish as another app.
2. Checks the payload: title required, uri required, title <= 500 chars, snippet <= 1000.
3. Checks the per-app quota: **500 items**. Beyond that the hub returns `QUOTA` instead of
   growing without limit.
4. Writes one row to `search_index` and notifies `content://com.nijatva.hub/search`.

## Rules for the publishing app

| Rule | Why |
|---|---|
| Publish a **title and a uri**, not the content | the hub must never hold the original |
| Uri must open something (`content://` or your own scheme) | tapping a result has to work |
| Call `remove` when an item is deleted | otherwise search shows ghosts |
| Never publish vault items | vault keeps its own provider and permission |
| Publish on change, not on every launch | avoids a full re-index |

## Suggested per app

| App | type | title | uri |
|---|---|---|---|
| Notes | `note` | note title | `nijatva://notes/<id>` |
| Files | `file` | file name | `content://com.nijatva.file.provider/file/<id>` |
| Photos | `photo` | date + album | `content://com.nijatva.photos.provider/photo/<id>` |
| Contacts | `contact` | display name | `nijatva://contacts/<id>` |
| Expenses | `expense` | "March invoice — ₹4,200" | `nijatva://expenses/<id>` |
