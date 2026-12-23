package com.example.project_management_backend.feature.auth.service;

/** Refuses logins for a while after several wrong passwords in a row. */
public interface LoginLockService {

    /**
     * Call before checking the password. Parallel logins of the same account wait for each other from here on,
     * so sending many guesses at once does not give extra attempts.
     *
     * @param userId null when the username is unknown; it is counted too, so a lock does not reveal who exists
     * @return the key for the other methods
     * @throws com.example.project_management_backend.common.exception.TooManyRequestsException while locked
     */
    String requireUnlocked(Long userId, String username);

    /**
     * @throws com.example.project_management_backend.common.exception.TooManyRequestsException
     *         when this was the last attempt
     */
    void addFailure(String key);

    void clear(String key);

    /** For a new password: the wrong attempts at the old one no longer matter. */
    void unlock(Long userId);
}
