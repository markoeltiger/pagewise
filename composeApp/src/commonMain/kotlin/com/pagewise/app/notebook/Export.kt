package com.pagewise.app.notebook

/**
 * Save a text file (notes/highlights export, PW-031). Returns true when the
 * content was saved or shared. Web has no file system access yet; returns false.
 */
expect fun exportTextFile(suggestedName: String, content: String): Boolean
