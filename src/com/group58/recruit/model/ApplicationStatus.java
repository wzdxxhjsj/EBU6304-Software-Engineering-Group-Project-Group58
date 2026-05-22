package com.group58.recruit.model;

/** Lifecycle state of a TA application from submission through MO/admin decisions. */
public enum ApplicationStatus {
    /** TA submitted; awaiting MO decision. */
    SUBMITTED,
    /** MO accepted the placement. */
    ACCEPTED,
    /** MO or admin rejected, or system auto-rejected. */
    REJECTED,
    /** MO rejected but TA opted in to admin reassignment. */
    WAITING_FOR_ASSIGNMENT,
    /** Admin moved the application to another module. */
    REASSIGNED,
}
