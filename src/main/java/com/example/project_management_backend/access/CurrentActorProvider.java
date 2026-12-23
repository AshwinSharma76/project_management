package com.example.project_management_backend.access;

public interface CurrentActorProvider {

    /** The logged-in user, read from the database for this request. */
    Actor current();
}
