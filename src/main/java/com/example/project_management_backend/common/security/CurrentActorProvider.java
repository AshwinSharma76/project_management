package com.example.project_management_backend.common.security;

public interface CurrentActorProvider {

    /** The logged-in user, read from the database for this request. */
    Actor current();
}
