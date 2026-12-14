# Publishing to nijatva-hub

The hub is the suite's **local search index**. An app publishes a few rows; the launcher's search
finds them. Nothing leaves the phone and no server is involved.

## What it is

```
authority     com.nijatva.hub
permission    com.nijatva.hub.permission.ACCESS_HUB
protection    signature
```

`signature` means only apps signed with the suite key can read or write. There is no user prompt,
because there is nothing to prompt about — a third-party app cannot ask.

## Why an index and not an intent

An intent asks one app at a time and waits. A search box that has to wake six apps to answer a
keystroke is a search box that lags. The hub is a table: one query, one result set, no app started.

## Publishing from your app

Your app writes rows when its data changes — on save, on delete, on restore. Not on launch, and not
on a timer.

```
insert   a note is saved
update   a note's title changes
delete   a note is deleted or moved to trash
```

The rule that matters: **publish what a person would search for.** A note's title and a line of its
body, not its file path. A file's name, not its size.

## The quota

500 rows per app. Past that the oldest go. A hub that grows without limit is a hub that slows every
launcher keystroke.

## What is published today

```
notes     notes and notebooks
file      starred files only
photos    albums only
```

Starred and albums, not every item: a search that returns 4,000 photos is a search that returns
nothing useful.

## Adding your app

```
1. add the permission to your class in policy/app-class-permissions.json
2. declare <uses-permission android:name="com.nijatva.hub.permission.ACCESS_HUB" />
3. publish on write, not on launch
4. cap at 500 rows
```

Step 1 first. CI fails if the manifest asks for a permission the class does not allow.

## The rule

**A stale index is worse than no index.** If an app publishes on save but not on delete, search
returns notes that no longer exist, and the person stops trusting the search box.
