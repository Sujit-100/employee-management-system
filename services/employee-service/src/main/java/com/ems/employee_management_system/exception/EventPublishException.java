package com.ems.employee_management_system.exception;

// The broker did not confirm an event, so it has to be sent again
public class EventPublishException extends RuntimeException {

    public EventPublishException(String message) {
        super(message);
    }

    public EventPublishException(String message, Throwable cause) {
        super(message, cause);
    }
}
