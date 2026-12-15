package com.apkgallery.ui.screens

/**
 * Identity of the full-screen image's painter subcomposition.
 *
 * Coil 2.7.0's `AsyncImagePainter` only observes `snapshotFlow { request }`, so
 * replacing the image loader for the same URI does not re-run the request. The
 * page mode must therefore be part of the Compose key used for the image: when
 * a pager page flips between current and inactive the old painter is forgotten
 * (its request is cancelled and its animation stops) and a fresh one decodes
 * with the appropriate loader. The item id keeps the key distinct if a page is
 * ever reused for a different item.
 */
internal fun photoPainterKey(itemId: Long, isCurrentPage: Boolean): String =
    "photo-$itemId-${if (isCurrentPage) "active" else "inactive"}"
