package com.group58.recruit.service;

import java.util.List;
import java.util.Optional;

import com.group58.recruit.model.Role;
import com.group58.recruit.model.User;
import com.group58.recruit.repository.UserRepository;

/**
 * Authentication and role-based access checks.
 */
public final class AuthService {

    /** Creates a service backed by the default user repository. */
    public AuthService() {
    }

    private final UserRepository users = new UserRepository();
    private User currentUser;

    /**
     * Validates credentials and selected role, then stores session user.
     *
     * @param qmId QM account id
     * @param password password from {@code users.json}
     * @param selectedRole role chosen on the login screen (must match account)
     * @return the logged-in user, or empty when credentials or role do not match
     */
    public Optional<User> login(String qmId, String password, Role selectedRole) {
        List<User> allUsers = users.findAll();
        for (User user : allUsers) {
            if (!user.getQmId().equals(qmId)) {
                continue;
            }
            if (!user.getPassword().equals(password)) {
                return Optional.empty();
            }
            if (user.getRole() != selectedRole) {
                return Optional.empty();
            }
            currentUser = user;
            return Optional.of(user);
        }
        return Optional.empty();
    }

    /**
     * Currently logged-in user, if any.
     *
     * @return session user after a successful {@link #login}
     */
    public Optional<User> getCurrentUser() {
        return Optional.ofNullable(currentUser);
    }

    /**
     * Whether the session user holds the given role.
     *
     * @param role role to check
     * @return {@code true} when logged in and roles match
     */
    public boolean hasRole(Role role) {
        return currentUser != null && currentUser.getRole() == role;
    }

    /** Clears the in-memory session (does not modify persisted users). */
    public void logout() {
        currentUser = null;
    }
}
