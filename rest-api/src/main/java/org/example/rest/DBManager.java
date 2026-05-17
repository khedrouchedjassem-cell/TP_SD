package org.example.rest;

import org.json.*;
import java.sql.*;
import java.util.*;

/**
 * Couche d'accès à la base de données MySQL.
 * 4 tables : users, emails, send, receive
 * Credentials modifiables via les constantes DB_USER / DB_PASS.
 */
public class DBManager {

    // ── Configuration ──────────────────────────────────────────
    private static final String DB_URL = "jdbc:mysql://localhost:3306/messagerie_db" +
            "?useSSL=false&serverTimezone=UTC" +
            "&allowPublicKeyRetrieval=true" +
            "&createDatabaseIfNotExist=true" +
            "&characterEncoding=UTF-8";
    private static final String DB_USER = "root";
    private static final String DB_PASS = "";

    // ── Init ───────────────────────────────────────────────────
    public DBManager() {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            initTables();
        } catch (Exception e) {
            System.err.println("[DB] Erreur init : " + e.getMessage());
        }
    }

    private Connection conn() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
    }

    /** Crée les tables si elles n'existent pas encore. */
    private void initTables() {
        String[] ddl = {
                "CREATE TABLE IF NOT EXISTS users (" +
                        "  id INT AUTO_INCREMENT PRIMARY KEY," +
                        "  username VARCHAR(100) NOT NULL UNIQUE," +
                        "  password VARCHAR(255) NOT NULL," +
                        "  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
                        ") ENGINE=InnoDB",

                "CREATE TABLE IF NOT EXISTS emails (" +
                        "  id INT AUTO_INCREMENT PRIMARY KEY," +
                        "  subject VARCHAR(500) DEFAULT '(no subject)'," +
                        "  body TEXT NOT NULL," +
                        "  sent_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
                        ") ENGINE=InnoDB",

                // Relation send(email, user) : expéditeur
                "CREATE TABLE IF NOT EXISTS `send` (" +
                        "  email_id INT NOT NULL," +
                        "  user_id  INT NOT NULL," +
                        "  PRIMARY KEY (email_id)," +
                        "  FOREIGN KEY (email_id) REFERENCES emails(id) ON DELETE CASCADE," +
                        "  FOREIGN KEY (user_id)  REFERENCES users(id)  ON DELETE CASCADE" +
                        ") ENGINE=InnoDB",

                // Relation receive(email, user) : destinataire(s)
                "CREATE TABLE IF NOT EXISTS `receive` (" +
                        "  email_id INT     NOT NULL," +
                        "  user_id  INT     NOT NULL," +
                        "  seen     BOOLEAN DEFAULT FALSE," +
                        "  deleted  BOOLEAN DEFAULT FALSE," +
                        "  PRIMARY KEY (email_id, user_id)," +
                        "  FOREIGN KEY (email_id) REFERENCES emails(id) ON DELETE CASCADE," +
                        "  FOREIGN KEY (user_id)  REFERENCES users(id)  ON DELETE CASCADE" +
                        ") ENGINE=InnoDB"
        };
        try (Connection c = conn()) {
            for (String sql : ddl)
                c.createStatement().execute(sql);
            System.out.println("[DB] Tables initialisées.");
        } catch (Exception e) {
            System.err.println("[DB] Erreur DDL : " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Authentification
    // ─────────────────────────────────────────────────────────────

    public boolean authenticate(String username, String password) throws SQLException {
        String sql = "SELECT id FROM users WHERE username=? AND password=?";
        try (Connection c = conn(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, password);
            return ps.executeQuery().next();
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Gestion des utilisateurs
    // ─────────────────────────────────────────────────────────────

    public boolean userExists(String username) throws SQLException {
        try (Connection c = conn();
                PreparedStatement ps = c.prepareStatement("SELECT id FROM users WHERE username=?")) {
            ps.setString(1, username);
            return ps.executeQuery().next();
        }
    }

    public JSONArray listUsers() throws SQLException {
        JSONArray arr = new JSONArray();
        try (Connection c = conn();
                ResultSet rs = c.createStatement().executeQuery("SELECT username FROM users ORDER BY username")) {
            while (rs.next())
                arr.put(rs.getString("username"));
        }
        return arr;
    }

    public boolean createUser(String username, String password) throws SQLException {
        if (userExists(username))
            return false;
        try (Connection c = conn();
                PreparedStatement ps = c.prepareStatement("INSERT INTO users(username,password) VALUES(?,?)")) {
            ps.setString(1, username);
            ps.setString(2, password);
            ps.executeUpdate();
            return true;
        }
    }

    public boolean updateUser(String username, String newPassword) throws SQLException {
        try (Connection c = conn();
                PreparedStatement ps = c.prepareStatement("UPDATE users SET password=? WHERE username=?")) {
            ps.setString(1, newPassword);
            ps.setString(2, username);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean deleteUser(String username) throws SQLException {
        try (Connection c = conn();
                PreparedStatement ps = c.prepareStatement("DELETE FROM users WHERE username=?")) {
            ps.setString(1, username);
            return ps.executeUpdate() > 0;
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Gestion des emails
    // ─────────────────────────────────────────────────────────────

    /**
     * Stocke un email dans les 3 tables : emails, send, receive.
     * 
     * @return true si success
     */
    public boolean storeEmail(String senderUsername, List<String> recipientUsernames,
            String subject, String body) throws SQLException {
        try (Connection c = conn()) {
            c.setAutoCommit(false);
            try {
                // 1 — Insérer dans emails
                PreparedStatement psEmail = c.prepareStatement(
                        "INSERT INTO emails(subject, body) VALUES(?,?)",
                        Statement.RETURN_GENERATED_KEYS);
                psEmail.setString(1, subject);
                psEmail.setString(2, body);
                psEmail.executeUpdate();

                ResultSet keys = psEmail.getGeneratedKeys();
                if (!keys.next()) {
                    c.rollback();
                    return false;
                }
                int emailId = keys.getInt(1);

                // 2 — Insérer dans send (expéditeur)
                PreparedStatement psSend = c.prepareStatement(
                        "INSERT INTO `send`(email_id, user_id)" +
                                " SELECT ?, id FROM users WHERE username=?");
                psSend.setInt(1, emailId);
                psSend.setString(2, senderUsername);
                psSend.executeUpdate();

                // 3 — Insérer dans receive (un par destinataire)
                PreparedStatement psRecv = c.prepareStatement(
                        "INSERT INTO `receive`(email_id, user_id)" +
                                " SELECT ?, id FROM users WHERE username=?");
                for (String recipient : recipientUsernames) {
                    psRecv.setInt(1, emailId);
                    psRecv.setString(2, recipient);
                    psRecv.executeUpdate();
                }

                c.commit();
                return true;
            } catch (Exception e) {
                c.rollback();
                throw new SQLException(e.getMessage());
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    /**
     * Récupère tous les emails non supprimés d'un destinataire.
     * Chaque objet JSON : {id, sender, subject, body, date, seen}
     */
    public JSONArray fetchEmails(String recipientUsername) throws SQLException {
        String sql = "SELECT e.id, u.username AS sender, e.subject, e.body," +
                "  DATE_FORMAT(e.sent_at,'%a, %d %b %Y %H:%i:%s +0000') AS sent_at," +
                "  r.seen" +
                " FROM emails e" +
                "  JOIN `send`    s  ON e.id = s.email_id" +
                "  JOIN users     u  ON s.user_id = u.id" +
                "  JOIN `receive` r  ON e.id = r.email_id" +
                "  JOIN users     ur ON r.user_id = ur.id" +
                " WHERE ur.username = ? AND r.deleted = FALSE" +
                " ORDER BY e.sent_at ASC";

        JSONArray arr = new JSONArray();
        try (Connection c = conn(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, recipientUsername);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                JSONObject o = new JSONObject();
                o.put("id", rs.getInt("id"));
                o.put("sender", rs.getString("sender"));
                o.put("subject", rs.getString("subject"));
                o.put("body", rs.getString("body"));
                o.put("date", rs.getString("sent_at"));
                o.put("seen", rs.getBoolean("seen"));
                arr.put(o);
            }
        }
        return arr;
    }

    /** Suppression logique d'un email pour UN destinataire (relation receive). */
    public boolean deleteEmail(int emailId, String recipientUsername) throws SQLException {
        String sql = "UPDATE `receive` r JOIN users u ON r.user_id = u.id" +
                " SET r.deleted = TRUE" +
                " WHERE r.email_id = ? AND u.username = ?";
        try (Connection c = conn(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, emailId);
            ps.setString(2, recipientUsername);
            return ps.executeUpdate() > 0;
        }
    }

    /** Marquer un email comme lu pour UN destinataire. */
    public boolean markSeen(int emailId, String recipientUsername) throws SQLException {
        String sql = "UPDATE `receive` r JOIN users u ON r.user_id = u.id" +
                " SET r.seen = TRUE" +
                " WHERE r.email_id = ? AND u.username = ?";
        try (Connection c = conn(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, emailId);
            ps.setString(2, recipientUsername);
            return ps.executeUpdate() > 0;
        }
    }
}
