package ro.mycode.onlinelibrary.books.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.NotFoundException;

public class BookNotFoundException extends NotFoundException {

    public BookNotFoundException(Long id) {
        super("Book with id " + id + " was not found");
    }
}
