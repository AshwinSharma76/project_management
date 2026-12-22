package com.example.project_management_backend.access;

public interface CurrentActorProvider {

    /** Reads the current state on every call, so role and permission changes apply immediately. */
    Actor current();
}
