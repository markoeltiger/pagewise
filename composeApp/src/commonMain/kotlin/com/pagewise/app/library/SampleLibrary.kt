package com.pagewise.app.library

import androidx.compose.ui.graphics.Color

/**
 * Sample data so the library UI (PW-015) is reviewable before import (PW-014) lands.
 * Replaced by real books from BookRepository in M2. Covers are placeholder colors
 * until cover extraction exists.
 */
data class SampleBook(
    val title: String,
    val author: String,
    val progressPercent: Int,
    val pagesLeft: Int,
    val cover: Color,
    val genre: String,
)

val genres = listOf("Novel", "Fiction", "Science fiction", "Fantasy", "Historical fiction", "Mystery", "Thriller", "Horror")

val continueReading = listOf(
    SampleBook("Little Women", "Louisa May Alcott", 81, 21, Color(0xFF3E5C43), "Novel"),
    SampleBook("The Great Gatsby", "F. Scott Fitzgerald", 68, 30, Color(0xFFE8A13C), "Fiction"),
    SampleBook("To Kill a Mockingbird", "Harper Lee", 93, 38, Color(0xFFF1E3C6), "Novel"),
    SampleBook("Pride and Prejudice", "Jane Austen", 55, 124, Color(0xFF8FA98F), "Novel"),
)

val libraryBooks = listOf(
    SampleBook("The Night Circus", "Erin Morgenstern", 0, 237, Color(0xFF1B1B22), "Fantasy"),
    SampleBook("Jane Eyre", "Charlotte Brontë", 0, 432, Color(0xFFE8D44D), "Novel"),
    SampleBook("Wuthering Heights", "Emily Brontë", 48, 175, Color(0xFFB4552D), "Novel"),
    SampleBook("Emma", "Jane Austen", 0, 438, Color(0xFF9FD4D9), "Novel"),
    SampleBook("Circe", "Madeline Miller", 8, 204, Color(0xFFD97B29), "Fantasy"),
    SampleBook("The Bell Jar", "Sylvia Plath", 23, 194, Color(0xFFEDE48F), "Fiction"),
    SampleBook("The Song of Achilles", "Madeline Miller", 0, 297, Color(0xFFE3B23C), "Historical fiction"),
    SampleBook("The Midnight Library", "Matt Haig", 0, 297, Color(0xFF22222B), "Fiction"),
)
