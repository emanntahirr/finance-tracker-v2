package com.emantahir.finance_tracker.exception;

/**
 * thrown when something doesnt exist or doesnt belong to the user
 * gets turned into a 404 by GlobalExceptionHandler
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
