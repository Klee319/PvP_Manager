package com.github.pvpmanager.manager;

import com.github.pvpmanager.database.SessionRepository;
import com.github.pvpmanager.model.PvPSession;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

public class SessionManager {
    private final Map<String, PvPSession> sessions = new ConcurrentHashMap<>();
    private final SessionRepository repo;
    private final Logger logger;
    private volatile String defaultSessionId = "";

    public SessionManager(SessionRepository repo, Logger logger) {
        this.repo = repo;
        this.logger = logger;
        loadAll();
    }

    private void loadAll() {
        List<PvPSession> loaded = repo.loadAllSessions();
        for (PvPSession session : loaded) {
            repo.loadTeams(session);
            sessions.put(session.id(), session);
        }
        defaultSessionId = repo.getDefaultSessionId();
        logger.info("Loaded " + sessions.size() + " PvP sessions.");
    }

    public PvPSession createSession(String id) {
        if (sessions.containsKey(id)) return null;
        PvPSession session = new PvPSession(id);
        sessions.put(id, session);
        repo.saveSession(session);
        return session;
    }

    public boolean deleteSession(String id) {
        PvPSession removed = sessions.remove(id);
        if (removed == null) return false;
        repo.deleteSession(id);
        if (defaultSessionId.equals(id)) {
            defaultSessionId = "";
            repo.setDefaultSessionId("");
        }
        return true;
    }

    public PvPSession getSession(String id) {
        return sessions.get(id);
    }

    public PvPSession resolveSession(String idOrNull) {
        if (idOrNull != null && !idOrNull.isEmpty()) {
            return sessions.get(idOrNull);
        }
        if (!defaultSessionId.isEmpty()) {
            return sessions.get(defaultSessionId);
        }
        return null;
    }

    public String defaultSessionId() {
        return defaultSessionId;
    }

    public boolean setDefaultSession(String id) {
        if (!sessions.containsKey(id)) return false;
        defaultSessionId = id;
        repo.setDefaultSessionId(id);
        return true;
    }

    public Collection<PvPSession> allSessions() {
        return Collections.unmodifiableCollection(sessions.values());
    }

    public List<String> sessionIds() {
        return new ArrayList<>(sessions.keySet());
    }

    public void saveSession(PvPSession session) {
        repo.saveSession(session);
    }
}
