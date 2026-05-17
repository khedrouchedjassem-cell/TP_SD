-- ============================================================
--  Script d'initialisation de la base de données messagerie_db
--  4 tables : users, emails, send, receive
-- ============================================================

CREATE DATABASE IF NOT EXISTS messagerie_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE messagerie_db;

-- ─── 1. Table users ──────────────────────────────────────────
CREATE TABLE IF NOT EXISTS users (
    id         INT AUTO_INCREMENT PRIMARY KEY,
    username   VARCHAR(100) NOT NULL UNIQUE,
    password   VARCHAR(255) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- ─── 2. Table emails ─────────────────────────────────────────
CREATE TABLE IF NOT EXISTS emails (
    id         INT AUTO_INCREMENT PRIMARY KEY,
    subject    VARCHAR(500) DEFAULT '(no subject)',
    body       TEXT         NOT NULL,
    sent_at    TIMESTAMP    DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- ─── 3. Relation send(email, user) ───────────────────────────
--  Un email a exactement UN expéditeur
CREATE TABLE IF NOT EXISTS send (
    email_id   INT NOT NULL,
    user_id    INT NOT NULL,
    PRIMARY KEY (email_id),
    FOREIGN KEY (email_id) REFERENCES emails(id) ON DELETE CASCADE,
    FOREIGN KEY (user_id)  REFERENCES users(id)  ON DELETE CASCADE
) ENGINE=InnoDB;

-- ─── 4. Relation receive(email, user) ────────────────────────
--  Un email peut avoir PLUSIEURS destinataires
--  seen    : marque de lecture (par destinataire)
--  deleted : suppression logique (par destinataire)
CREATE TABLE IF NOT EXISTS receive (
    email_id   INT     NOT NULL,
    user_id    INT     NOT NULL,
    seen       BOOLEAN DEFAULT FALSE,
    deleted    BOOLEAN DEFAULT FALSE,
    PRIMARY KEY (email_id, user_id),
    FOREIGN KEY (email_id) REFERENCES emails(id) ON DELETE CASCADE,
    FOREIGN KEY (user_id)  REFERENCES users(id)  ON DELETE CASCADE
) ENGINE=InnoDB;

-- ─── Procédures stockées ─────────────────────────────────────

DELIMITER //

-- Vérification des identifiants
CREATE PROCEDURE IF NOT EXISTS authenticate_user(
    IN p_username VARCHAR(100),
    IN p_password VARCHAR(255)
)
BEGIN
    SELECT id FROM users WHERE username = p_username AND password = p_password;
END //

-- Stockage d'un email + relations
CREATE PROCEDURE IF NOT EXISTS store_email(
    IN p_sender    VARCHAR(100),
    IN p_subject   VARCHAR(500),
    IN p_body      TEXT
)
BEGIN
    DECLARE v_email_id INT;
    DECLARE v_sender_id INT;

    INSERT INTO emails (subject, body) VALUES (p_subject, p_body);
    SET v_email_id  = LAST_INSERT_ID();
    SET v_sender_id = (SELECT id FROM users WHERE username = p_sender);

    IF v_sender_id IS NOT NULL THEN
        INSERT INTO send (email_id, user_id) VALUES (v_email_id, v_sender_id);
    END IF;

    SELECT v_email_id AS email_id;
END //

-- Récupération des emails d'un destinataire
CREATE PROCEDURE IF NOT EXISTS fetch_emails(IN p_username VARCHAR(100))
BEGIN
    SELECT e.id,
           u.username                                                      AS sender,
           e.subject,
           e.body,
           DATE_FORMAT(e.sent_at, '%a, %d %b %Y %H:%i:%s +0000')          AS sent_at,
           r.seen
    FROM   emails e
    JOIN   send    s  ON e.id = s.email_id
    JOIN   users   u  ON s.user_id = u.id
    JOIN   receive r  ON e.id = r.email_id
    JOIN   users   ur ON r.user_id = ur.id
    WHERE  ur.username = p_username
      AND  r.deleted   = FALSE
    ORDER  BY e.sent_at ASC;
END //

-- Suppression logique (par destinataire)
CREATE PROCEDURE IF NOT EXISTS delete_email(
    IN p_email_id  INT,
    IN p_username  VARCHAR(100)
)
BEGIN
    UPDATE receive r
    JOIN   users   u ON r.user_id = u.id
    SET    r.deleted = TRUE
    WHERE  r.email_id = p_email_id
      AND  u.username = p_username;
END //

-- Marquer comme lu
CREATE PROCEDURE IF NOT EXISTS mark_seen(
    IN p_email_id INT,
    IN p_username VARCHAR(100)
)
BEGIN
    UPDATE receive r
    JOIN   users   u ON r.user_id = u.id
    SET    r.seen = TRUE
    WHERE  r.email_id = p_email_id
      AND  u.username = p_username;
END //

-- Mise à jour du mot de passe
CREATE PROCEDURE IF NOT EXISTS update_password(
    IN p_username VARCHAR(100),
    IN p_password VARCHAR(255)
)
BEGIN
    UPDATE users SET password = p_password WHERE username = p_username;
END //

DELIMITER ;

-- ─── Données de test ─────────────────────────────────────────
INSERT IGNORE INTO users (username, password) VALUES
    ('admin',  'admin'),
    ('alice',  'alice'),
    ('bob',    'bob');
