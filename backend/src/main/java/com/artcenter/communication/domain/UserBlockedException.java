package com.artcenter.communication.domain;

public class UserBlockedException extends RuntimeException {

    public UserBlockedException() {
        super("You cannot initiate a conversation with this user.");
    }
}
