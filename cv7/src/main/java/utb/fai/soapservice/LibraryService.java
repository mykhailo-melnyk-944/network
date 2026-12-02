package utb.fai.soapservice;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import utb.fai.soapservice.Model.AuthorPersistent;
import utb.fai.soapservice.Model.BookPersistent;
import utb.fai.soapservice.Repository.AuthorRepository;
import utb.fai.soapservice.Repository.BookRepository;

@Service
public class LibraryService {

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private AuthorRepository authorRepository;

    @Transactional(readOnly = true)
    public AuthorPersistent getAuthor(long authorId) {
        return authorRepository.findById(authorId)
                .orElseThrow(() -> new LibraryException("Author with id " + authorId + " not found"));
    }

    @Transactional(readOnly = true)
    public BookPersistent getBook(long bookId) {
        return bookRepository.findById(bookId)
                .orElseThrow(() -> new LibraryException("Book with id " + bookId + " not found"));
    }

    @Transactional
    public BookPersistent createBook(String title, long authorId) {
        requireText(title, "title");
        AuthorPersistent author = getAuthor(authorId);
        return bookRepository.save(new BookPersistent(title.trim(), author));
    }

    @Transactional
    public BookPersistent updateBook(long bookId, String title, long authorId) {
        BookPersistent book = getBook(bookId);
        requireText(title, "title");
        AuthorPersistent author = getAuthor(authorId);
        book.setTitle(title.trim());
        book.setAuthor(author);
        return bookRepository.save(book);
    }

    @Transactional
    public void deleteBook(long bookId) {
        bookRepository.delete(getBook(bookId));
    }

    @Transactional
    public AuthorPersistent createAuthor(String name, String surname) {
        requireSingleWord(name, "name");
        requireSingleWord(surname, "surname");
        return authorRepository.save(new AuthorPersistent(name.trim(), surname.trim()));
    }

    @Transactional
    public void deleteAuthor(long authorId) {
        AuthorPersistent author = getAuthor(authorId);
        bookRepository.deleteByAuthorId(author.getId());
        authorRepository.delete(author);
    }

    private void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new LibraryException("Parameter " + field + " must not be empty");
        }
    }

    private void requireSingleWord(String value, String field) {
        requireText(value, field);
        if (!value.trim().matches("\\S+")) {
            throw new LibraryException("Parameter " + field + " must consist of a single word");
        }
    }
}
