package org.example;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.nio.file.*;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.security.Key;
import java.util.*;

public class AuthServiceImpl extends UnicastRemoteObject implements IAuthService {

    private static final String USERS_FILE = "users.json";
    private static final String SECRET = "ThisIsASecretKeyForJWTGenerationMin256Bits!!";
    private static final Key KEY = Keys.hmacShaKeyFor(SECRET.getBytes());
    private static final long TOKEN_EXPIRY_MS = 3600_000; // 1 heure

    private final Set<String> activeTokens = new HashSet<>();

    public AuthServiceImpl() throws RemoteException {
        super();
        // Make sure file exists
        ensureFileExists();
    }

    // ── JSON (using org.json for robust parsing) ───────────────────────────────

    private void ensureFileExists() {
        File f = new File(USERS_FILE);
        if (!f.exists()) {
            try {
                Files.writeString(f.toPath(), "[]");
            } catch (IOException e) {
                System.err.println("Erreur création users.json : " + e.getMessage());
            }
        }
    }

    private synchronized JSONArray loadUsers() {
        try {
            String content = Files.readString(Path.of(USERS_FILE)).trim();
            if (content.isEmpty()) return new JSONArray();
            return new JSONArray(content);
        } catch (IOException e) {
            System.err.println("Erreur lecture users.json : " + e.getMessage());
            return new JSONArray();
        }
    }

    private synchronized void saveUsers(JSONArray users) {
        try {
            Files.writeString(Path.of(USERS_FILE), users.toString(2));
        } catch (IOException e) {
            System.err.println("Erreur écriture users.json : " + e.getMessage());
        }
    }

    // ── JWT ───────────────────────────────────────────────────────────────────

    private String generateToken(String username) {
        return Jwts.builder()
                .setSubject(username)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + TOKEN_EXPIRY_MS))
                .signWith(KEY, SignatureAlgorithm.HS256)
                .compact();
    }

    // ── IAuthService ──────────────────────────────────────────────────────────

    @Override
    public synchronized String login(String username, String password) throws RemoteException {
        JSONArray users = loadUsers();
        for (int i = 0; i < users.length(); i++) {
            JSONObject u = users.getJSONObject(i);
            if (u.optString("username").equals(username) && u.optString("password").equals(password)) {
                String token = generateToken(username);
                activeTokens.add(token);
                System.out.println("LOGIN OK : " + username + " → token généré");
                return token;
            }
        }
        System.out.println("LOGIN FAIL : " + username);
        return null;
    }

    @Override
    public synchronized void logout(String token) throws RemoteException {
        activeTokens.remove(token);
        System.out.println("LOGOUT : token invalidé");
    }

    @Override
    public boolean verifyToken(String token) throws RemoteException {
        if (!activeTokens.contains(token)) return false;
        try {
            Jwts.parserBuilder().setSigningKey(KEY).build().parseClaimsJws(token);
            return true;
        } catch (JwtException e) {
            activeTokens.remove(token);
            return false;
        }
    }

    @Override
    public String getUserFromToken(String token) throws RemoteException {
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(KEY).build()
                    .parseClaimsJws(token).getBody();
            return claims.getSubject();
        } catch (JwtException e) { return null; }
    }

    @Override
    public synchronized boolean createUser(String username, String password) throws RemoteException {
        JSONArray users = loadUsers();
        for (int i = 0; i < users.length(); i++) {
            if (users.getJSONObject(i).optString("username").equals(username)) return false;
        }
        JSONObject newUser = new JSONObject();
        newUser.put("username", username);
        newUser.put("password", password);
        users.put(newUser);
        saveUsers(users);
        System.out.println("USER CRÉÉ : " + username);
        return true;
    }

    @Override
    public synchronized boolean updateUser(String username, String newPassword) throws RemoteException {
        JSONArray users = loadUsers();
        for (int i = 0; i < users.length(); i++) {
            JSONObject u = users.getJSONObject(i);
            if (u.optString("username").equals(username)) {
                u.put("password", newPassword);
                saveUsers(users);
                System.out.println("USER MIS À JOUR : " + username);
                return true;
            }
        }
        return false;
    }

    @Override
    public synchronized boolean deleteUser(String username) throws RemoteException {
        JSONArray users = loadUsers();
        for (int i = 0; i < users.length(); i++) {
            if (users.getJSONObject(i).optString("username").equals(username)) {
                users.remove(i);
                saveUsers(users);
                System.out.println("USER SUPPRIMÉ : " + username);
                return true;
            }
        }
        return false;
    }

    @Override
    public synchronized List<String> listUsers() throws RemoteException {
        JSONArray users = loadUsers();
        List<String> list = new ArrayList<>();
        for (int i = 0; i < users.length(); i++) {
            list.add(users.getJSONObject(i).optString("username"));
        }
        return list;
    }

    @Override
    public synchronized boolean userExists(String username) throws RemoteException {
        JSONArray users = loadUsers();
        for (int i = 0; i < users.length(); i++) {
            if (users.getJSONObject(i).optString("username").equals(username)) return true;
        }
        return false;
    }
}