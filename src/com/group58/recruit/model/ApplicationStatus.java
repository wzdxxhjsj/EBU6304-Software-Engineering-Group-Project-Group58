package com.group58.recruit.model;

/** Lifecycle state of a TA application from submission through MO/admin decisions. */
public enum ApplicationStatus {
    SUBMITTED,
    ACCEPTED,
    REJECTED,
    WAITING_FOR_ASSIGNMENT,
    REASSIGNED,
}
