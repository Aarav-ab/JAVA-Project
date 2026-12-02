package com.nagrikconnect.service;

import com.nagrikconnect.model.Complaint.Draft;
import com.nagrikconnect.model.User;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Holds the currently authenticated user session and multi-step complaint wizard draft.
 */
public final class SessionManager {

    private static final SessionManager INSTANCE = new SessionManager();

    private User currentUser;
    private final Draft complaintDraft = new Draft();
    private final List<Runnable> sessionListeners = new CopyOnWriteArrayList<>();

    private SessionManager() {
    }

    public static SessionManager getInstance() {
        return INSTANCE;
    }

    public User getCurrentUser() { return currentUser; }

    public void setCurrentUser(User user) {
        this.currentUser = user;
        for (Runnable listener : sessionListeners) listener.run();
    }

    public void clearSession() {
        this.currentUser = null;
        this.complaintDraft.reset();
        for (Runnable listener : sessionListeners) listener.run();
    }

    public Draft getComplaintDraft() { return complaintDraft; }
    public void addSessionListener(Runnable listener) { sessionListeners.add(listener); }
    public void removeSessionListener(Runnable listener) { sessionListeners.remove(listener); }
}
