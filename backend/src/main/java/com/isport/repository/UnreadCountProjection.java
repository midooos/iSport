package com.isport.repository;

public interface UnreadCountProjection {

    Long getEventId();

    String getEventTitle();

    long getUnreadCount();
}
