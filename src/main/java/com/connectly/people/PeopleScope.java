package com.connectly.people;

/** Which people to list. */
public enum PeopleScope {
    /** Everyone who chose to be listed. */
    ALL,
    /** People with a pin within a radius of the caller, nearest first. */
    NEARBY,
    /** People in one country, or one region of it. */
    ZONE,
    /** The caller's friends. */
    FRIENDS,
    /** People who are online right now. */
    ONLINE
}
