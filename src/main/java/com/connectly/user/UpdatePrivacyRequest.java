package com.connectly.user;

/** Partial update: fields left out (null) are not changed. */
public record UpdatePrivacyRequest(Boolean listed, Boolean showOnline, Boolean allowStrangerMessages) {
}
