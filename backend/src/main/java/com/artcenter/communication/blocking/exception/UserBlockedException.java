
package com.artcenter.communication.blocking.exception;

public class UserBlockedException extends RuntimeException {

    public UserBlockedException() {
        super("You cannot initiate a conversation with this user.");
    }
}
