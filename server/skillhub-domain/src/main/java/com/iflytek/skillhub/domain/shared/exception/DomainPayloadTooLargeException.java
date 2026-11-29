package com.iflytek.skillhub.domain.shared.exception;

/** The requested file exceeds the byte limit for this response. */
public class DomainPayloadTooLargeException extends LocalizedDomainException {

    public DomainPayloadTooLargeException(String messageCode, Object... messageArgs) {
        super(messageCode, messageArgs);
    }

    @Override
    public int statusCode() {
        return 413;
    }
}
