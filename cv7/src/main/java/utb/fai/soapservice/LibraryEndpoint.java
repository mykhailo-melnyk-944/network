package utb.fai.soapservice;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

import utb.fai.soapservice.Model.AuthorPersistent;
import utb.fai.soapservice.Model.BookPersistent;

import com.example.book_web_service.Author;
import com.example.book_web_service.Book;
import com.example.book_web_service.CreateAuthorRequest;
import com.example.book_web_service.CreateAuthorResponse;
import com.example.book_web_service.CreateBookRequest;
import com.example.book_web_service.CreateBookResponse;
import com.example.book_web_service.DeleteAuthorRequest;
import com.example.book_web_service.DeleteAuthorResponse;
import com.example.book_web_service.DeleteBookRequest;
import com.example.book_web_service.DeleteBookResponse;
import com.example.book_web_service.GetAuthorRequest;
import com.example.book_web_service.GetAuthorResponse;
import com.example.book_web_service.GetBookRequest;
import com.example.book_web_service.GetBookResponse;
import com.example.book_web_service.UpdateBookRequest;
import com.example.book_web_service.UpdateBookResponse;

@Endpoint
public class LibraryEndpoint {
    private static final String NAMESPACE_URI = "http://example.com/book-web-service";

    @Autowired
    private LibraryService libraryService;

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "getBookRequest")
    @ResponsePayload
    public GetBookResponse getBook(@RequestPayload GetBookRequest request) {
        GetBookResponse response = new GetBookResponse();
        response.setBook(toBook(libraryService.getBook(request.getBookId())));
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "createBookRequest")
    @ResponsePayload
    public CreateBookResponse createBook(@RequestPayload CreateBookRequest request) {
        Book book = requireBook(request.getBook());
        CreateBookResponse response = new CreateBookResponse();
        response.setBook(toBook(libraryService.createBook(book.getTitle(), book.getAuthorID())));
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "updateBookRequest")
    @ResponsePayload
    public UpdateBookResponse updateBook(@RequestPayload UpdateBookRequest request) {
        Book book = requireBook(request.getBook());
        UpdateBookResponse response = new UpdateBookResponse();
        response.setBook(toBook(libraryService.updateBook(request.getBookId(), book.getTitle(), book.getAuthorID())));
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "deleteBookRequest")
    @ResponsePayload
    public DeleteBookResponse deleteBook(@RequestPayload DeleteBookRequest request) {
        libraryService.deleteBook(request.getBookId());
        DeleteBookResponse response = new DeleteBookResponse();
        response.setMessage("Book with id " + request.getBookId() + " was deleted");
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "getAuthorRequest")
    @ResponsePayload
    public GetAuthorResponse getAuthor(@RequestPayload GetAuthorRequest request) {
        GetAuthorResponse response = new GetAuthorResponse();
        response.setAuthor(toAuthor(libraryService.getAuthor(request.getAuthorId())));
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "createAuthorRequest")
    @ResponsePayload
    public CreateAuthorResponse createAuthor(@RequestPayload CreateAuthorRequest request) {
        Author author = request.getAuthor();
        if (author == null) {
            throw new LibraryException("Parameter author is missing");
        }
        CreateAuthorResponse response = new CreateAuthorResponse();
        response.setAuthor(toAuthor(libraryService.createAuthor(author.getName(), author.getSurname())));
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "deleteAuthorRequest")
    @ResponsePayload
    public DeleteAuthorResponse deleteAuthor(@RequestPayload DeleteAuthorRequest request) {
        libraryService.deleteAuthor(request.getAuthorId());
        DeleteAuthorResponse response = new DeleteAuthorResponse();
        response.setMessage("Author with id " + request.getAuthorId() + " was deleted");
        return response;
    }

    private Book requireBook(Book book) {
        if (book == null) {
            throw new LibraryException("Parameter book is missing");
        }
        return book;
    }

    private Book toBook(BookPersistent entity) {
        Book book = new Book();
        book.setId(entity.getId());
        book.setTitle(entity.getTitle());
        book.setAuthorID(entity.getAuthor().getId());
        return book;
    }

    private Author toAuthor(AuthorPersistent entity) {
        Author author = new Author();
        author.setId(entity.getId());
        author.setName(entity.getName());
        author.setSurname(entity.getSurname());
        return author;
    }
}
