package com.pagewise.core.usecase

import com.pagewise.core.model.Book
import com.pagewise.core.repository.BookImportInput
import com.pagewise.core.repository.BookRepository
import com.pagewise.core.repository.ReadingProgressRepository
import com.pagewise.core.model.ReadingProgress
import kotlinx.coroutines.flow.Flow

class GetLibrary(private val books: BookRepository) {
    operator fun invoke(): Flow<List<Book>> = books.observeBooks()
}

class ImportBook(private val books: BookRepository) {
    suspend operator fun invoke(input: BookImportInput): Book = books.importBook(input)
}

class UpdateReadingProgress(private val progress: ReadingProgressRepository) {
    suspend operator fun invoke(value: ReadingProgress) = progress.saveProgress(value)
}
