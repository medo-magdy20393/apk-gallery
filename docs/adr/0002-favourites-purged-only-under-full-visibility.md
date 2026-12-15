# Favourites are purged only under full visibility

Favourites are removed as stale only when Gallery has **Full** Media Access
and no Locked Folders are hidden. With PhotosOnly, SelectedPhotos or None
access, an item missing from the current snapshot may simply be outside the
user's grant, so its Favourite is kept. Ignored folders remain part of the
stale check and are not considered missing. A failed media query produces no
new snapshot, so it cannot trigger a purge.

This refines the self-healing behaviour recorded in ADR 0001. The optional
seven-day missing-item grace period is not included in this decision.

The former Android 14 compatibility behavior requested only
`READ_MEDIA_IMAGES` and `READ_MEDIA_VIDEO`. Android could report both as
granted while limiting MediaStore to selected items unless the runtime request
also opted into `READ_MEDIA_VISUAL_USER_SELECTED`; a manifest declaration
alone did not establish that opt-in. That former grant set was not trusted as
Full for stale-favourite purging. The shipped adapted runtime request
explicitly requests `READ_MEDIA_VISUAL_USER_SELECTED` together with applicable
image and video permissions. A Full result from this foreground request
establishes process trust; unknown or otherwise untrusted grants can browse
but cannot authorize purge. `ON_PAUSE` revokes that trust. A current successful
complete MediaStore query under the trusted Full grant is still required, so
replayed or failed-query snapshots cannot authorize purge.

Ticket 08 shipped this behavior: the resolver retains Full precedence for a
trustworthy grant set, the runtime request explicitly includes
`READ_MEDIA_VISUAL_USER_SELECTED`, and each shared snapshot emission carries
its own completeness provenance. A replayed app-scoped snapshot produced under
partial access cannot become purge-authoritative because live permission
checks later report Full; after a permission transition, purge waits for a
successful complete MediaStore query under the trusted Full grant. Grants
whose request history is unknown allow browsing but do not establish trust or
permit purge. Ignored folders remain part of the stale check and are not
considered missing; any hidden Locked Folder prevents purge. No missing-item
grace period is used.
