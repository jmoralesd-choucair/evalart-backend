package com.evalart.franchises.audit;

public enum ActorChannel {

    API("api"),
    PANEL("panel");

    public static final Class<ActorChannel> CONTEXT_KEY = ActorChannel.class;

    private final String actor;

    ActorChannel(String actor) {
        this.actor = actor;
    }

    public String actor() {
        return actor;
    }
}
