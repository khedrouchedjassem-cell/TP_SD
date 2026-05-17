package org.example;

import javax.swing.SwingUtilities;
import org.example.rest.RestApiServer;

public class MailServerLauncher {
    public static void main(String[] args) {
        // Lancement du serveur REST en premier (non bloquant car on ne l'attend pas ici, 
        // mais il doit être prêt pour les GUIs)
        new Thread(() -> {
            try {
                new RestApiServer().start();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();

        SwingUtilities.invokeLater(() -> {
            SmtpServerGUI smtp = new SmtpServerGUI();
            smtp.setLocation(0, 0);
            smtp.setVisible(true);

            Pop3ServerGUI pop3 = new Pop3ServerGUI();
            pop3.setLocation(720, 0);
            pop3.setVisible(true);

            ImapServerGUI imap = new ImapServerGUI();
            imap.setLocation(360, 520);
            imap.setVisible(true);
        });
    }
}