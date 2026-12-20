# Media Analysis is computed on the device and never leaves it

Media Analysis is an app-private record per Media Item stored in the local Room
database (`media_analysis`, schema v4), keyed by the Media Store id and video
flag. It holds the byte size, modification time, an optional SHA-256 content
hash and an optional 64-bit difference hash. Nothing is uploaded or shared.
The app source manifest declares no network permission, and the merged debug
and release manifests contain no `INTERNET` permission. WorkManager's library
manifest contributes its standard `ACCESS_NETWORK_STATE`, `WAKE_LOCK`,
`RECEIVE_BOOT_COMPLETED` and `FOREGROUND_SERVICE` permissions; Gallery performs
no network access and does not run analysis as a foreground service.

## What is computed

Only visible Media Items are analysed, respecting the current Media Access and
the Ignore List. Items are grouped by byte size first, and a SHA-256 content
hash is computed only for items that collide with another item's size. Photos
receive a 64-bit difference hash from a small thumbnail; Videos do not get a
perceptual hash. Album labels for Topics/image recognition are not part of
release 2.1.

Records are local cache-like data: Cleanup uses a record only while it is still
fresh for its Media Item (same key, size and modification time), so a stale
record can never produce a suggestion. "Start over" clears the stored records
and schedules a fresh analysis.

## When it runs

Analysis starts only after the user first opens Cleanup. Opening Cleanup
activates the scheduler; it never runs as a surprise beforehand. The scheduler
then enqueues analysis whenever visible Media Items lack a fresh, complete
record, so later runs are incremental and resume where an interrupted run
stopped. Analysis runs as unique WorkManager work with a battery-not-low
constraint; Gallery does not enqueue it as a foreground service and shows no
notification. Progress is derived by comparing stored records against the
visible Media Items.

## Deletion stays mediated

Cleanup only suggests Duplicate Groups, Similar Groups, large Videos and
Screenshots. It never deletes directly: Cleanup delegates Trash to the single
`MediaActions` owner, whose `delete` behavior follows the platform. Android 11+
(API 30+) requests Android Trash through `MediaStore.createTrashRequest` with
system confirmation. Android 10 (API 29) deletes through the provider and
prompts for recoverable-delete consent when the provider requires it. Android
8–9 (API 26–28) deletes through the provider without a system dialog. Favourites
are updated only for items the system or provider confirms.
