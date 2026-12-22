package com.isport.repository;

public interface UnreadCountProjection {

    Long getEventId();

    long getUnreadCount();
}
