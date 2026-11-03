package com.connectly.social;

/** How the viewer is connected to another user, from the viewer's side. */
public enum Relationship {
    NONE,
    FRIENDS,
    /** The viewer has asked them and is waiting. */
    REQUEST_SENT,
    /** They have asked the viewer, who can accept. */
    REQUEST_RECEIVED
}
