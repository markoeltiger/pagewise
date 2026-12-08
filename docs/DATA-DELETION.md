# Data deletion and retention

- **Delete a document**: Edit book > Delete book (asks for confirmation). The book is removed locally and marked
  deleted on the server (soft delete, so other devices drop it), and its file is removed from cloud storage.
  Highlights, notes and bookmarks of that book are removed on other devices when they sync the deletion.
- **Delete all cloud data**: Settings > Data > Delete my cloud data. Removes every row you own (books,
  collections, notes, highlights, bookmarks, reading progress) and every file in your storage folder. Data on
  the current device is not touched; sign out and remove local data separately if you want a full wipe.
- **Retention**: soft-deleted rows (tombstones) stay on the server so other devices can learn about the deletion;
  "Delete my cloud data" removes them too. Nothing is kept in backups by Pagewise itself; the hosting provider's
  own backup policy applies. Deleting the sign-in account itself is not available from the app yet (needs a server
  function); it is tracked as a follow-up.
