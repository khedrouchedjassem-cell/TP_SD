-- Script d'initialisation manuel pour MySQL (XAMPP / phpMyAdmin)
-- Créez d'abord la base de données : CREATE DATABASE messagerie_db;

USE messagerie_db;

-- 1. Table des utilisateurs
CREATE TABLE IF NOT EXISTS users (
  id INT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(100) NOT NULL UNIQUE,
  password VARCHAR(255) NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- 2. Table des emails (contenu)
CREATE TABLE IF NOT EXISTS emails (
  id INT AUTO_INCREMENT PRIMARY KEY,
  subject VARCHAR(500) DEFAULT '(no subject)',
  body TEXT NOT NULL,
  sent_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- 3. Relation d'envoi (Expéditeur)
CREATE TABLE IF NOT EXISTS `send` (
  email_id INT NOT NULL,
  user_id  INT NOT NULL,
  PRIMARY KEY (email_id),
  FOREIGN KEY (email_id) REFERENCES emails(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id)  REFERENCES users(id)  ON DELETE CASCADE
) ENGINE=InnoDB;

-- 4. Relation de réception (Destinataires)
CREATE TABLE IF NOT EXISTS `receive` (
  email_id INT     NOT NULL,
  user_id  INT     NOT NULL,
  seen     BOOLEAN DEFAULT FALSE,
  deleted  BOOLEAN DEFAULT FALSE,
  PRIMARY KEY (email_id, user_id),
  FOREIGN KEY (email_id) REFERENCES emails(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id)  REFERENCES users(id)  ON DELETE CASCADE
) ENGINE=InnoDB;
