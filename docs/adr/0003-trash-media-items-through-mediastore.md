# Trash Media Items through MediaStore

On Android 11 and later, the gallery's delete action requests that MediaStore
move selected Media Items to Trash. A successful `RESULT_OK` from the system
request is treated as confirmation that the requested items were trashed;
only then are their app-private Favourite records removed. Cancellation leaves
Favourites unchanged. Older Android versions continue to delete items directly
and remove only Favourite records for items the provider confirms deleted.

The UI describes this action as moving items to Trash because Android schedules
them for permanent removal after 30 days.
