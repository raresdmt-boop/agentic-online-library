package ro.mycode.onlinelibrary.system.exceptions;

public abstract class NotFoundException extends RuntimeException {

    protected NotFoundException(String message) {
        super(message);
    }
}
