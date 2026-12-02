package com.emantahir.finance_tracker.exception;

/**
 * thrown when we cant get a real price for a symbol
 * (bad symbol, or the market data api is down / rate limited)
 */
public class PriceUnavailableException extends RuntimeException {

    public PriceUnavailableException(String message) {
        super(message);
    }
}
