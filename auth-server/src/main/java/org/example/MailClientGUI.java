package org.example;

import javax.swing.*;
import java.awt.*;
import org.example.rest.RestApiClient;

public class MailClientGUI extends JFrame {

    private String loggedPass   = null;
    private String loggedUser   = null;

    private JTextField txtUser;
    private JPasswordField txtPass;
    private JLabel statusLabel;
    private JButton btnSmtp, btnPop3, btnImap, btnLogout;

    public MailClientGUI() {
        setTitle("Portail de Messagerie (REST)");
        setSize(500, 400);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        initComponents();
    }

    private void initComponents() {
        JPanel main = new JPanel(new BorderLayout(10,10));
        main.setBorder(BorderFactory.createEmptyBorder(20,20,20,20));
        main.setBackground(new Color(30,30,30));

        // ── Titre ─────────────────────────────────────────────────────────────
        JLabel title = new JLabel("Serveur de Messagerie", JLabel.CENTER);
        title.setFont(new Font("Monospaced", Font.BOLD, 18));
        title.setForeground(new Color(180,100,255));
        title.setBorder(BorderFactory.createEmptyBorder(0,0,10,0));
        main.add(title, BorderLayout.NORTH);

        // ── Formulaire login ──────────────────────────────────────────────────
        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBackground(new Color(40,40,40));
        formPanel.setBorder(BorderFactory.createEmptyBorder(15,15,15,15));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6,6,6,6);
        gbc.fill   = GridBagConstraints.HORIZONTAL;

        gbc.gridx=0; gbc.gridy=0; formPanel.add(label("Utilisateur :"), gbc);
        gbc.gridx=1; txtUser = new JTextField(15); formPanel.add(txtUser, gbc);

        gbc.gridx=0; gbc.gridy=1; formPanel.add(label("Mot de passe :"), gbc);
        gbc.gridx=1; txtPass = new JPasswordField(15); formPanel.add(txtPass, gbc);

        JButton btnLogin = makeButton("🔐 Se connecter", new Color(50,100,200));
        btnLogin.addActionListener(e -> login());
        gbc.gridx=0; gbc.gridy=2; gbc.gridwidth=2;
        formPanel.add(btnLogin, gbc);

        statusLabel = new JLabel("● Non connecté", JLabel.CENTER);
        statusLabel.setFont(new Font("Monospaced", Font.BOLD, 13));
        statusLabel.setForeground(new Color(200,80,80));
        gbc.gridy=3; formPanel.add(statusLabel, gbc);

        main.add(formPanel, BorderLayout.CENTER);

        // ── Boutons serveurs ──────────────────────────────────────────────────
        JPanel serverPanel = new JPanel(new GridLayout(1,4,10,0));
        serverPanel.setBackground(new Color(30,30,30));
        serverPanel.setBorder(BorderFactory.createEmptyBorder(10,0,0,0));

        btnSmtp  = makeButton("📤 SMTP",  new Color(50,150,50));
        btnPop3  = makeButton("📥 POP3",  new Color(255,140,0));
        btnImap  = makeButton("📬 IMAP",  new Color(100,50,200));
        btnLogout= makeButton("🚪 Logout", new Color(150,50,50));

        btnSmtp.setEnabled(false);
        btnPop3.setEnabled(false);
        btnImap.setEnabled(false);
        btnLogout.setEnabled(false);

        btnSmtp.addActionListener(e -> openSmtpClient());
        btnPop3.addActionListener(e -> openPop3Client());
        btnImap.addActionListener(e -> openImapClient());
        btnLogout.addActionListener(e -> logout());

        serverPanel.add(btnSmtp);
        serverPanel.add(btnPop3);
        serverPanel.add(btnImap);
        serverPanel.add(btnLogout);
        main.add(serverPanel, BorderLayout.SOUTH);

        add(main);
    }

    private void login() {
        String user = txtUser.getText().trim();
        String pass = new String(txtPass.getPassword()).trim();
        if (user.isEmpty() || pass.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Remplissez les deux champs.");
            return;
        }
        try {
            if (RestApiClient.authenticate(user, pass)) {
                loggedPass   = pass;
                loggedUser   = user;
                statusLabel.setText("● Connecté en tant que : " + user);
                statusLabel.setForeground(new Color(80,200,80));
                btnSmtp.setEnabled(true);
                btnPop3.setEnabled(true);
                btnImap.setEnabled(true);
                btnLogout.setEnabled(true);
            } else {
                statusLabel.setText("● Authentification échouée");
                statusLabel.setForeground(new Color(200,80,80));
                JOptionPane.showMessageDialog(this,
                        "Identifiants incorrects.", "Erreur", JOptionPane.ERROR_MESSAGE);
            }
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Erreur API : " + e.getMessage());
        }
    }

    private void logout() {
        loggedPass   = null;
        loggedUser   = null;
        statusLabel.setText("● Non connecté");
        statusLabel.setForeground(new Color(200,80,80));
        txtUser.setText("");
        txtPass.setText("");
        btnSmtp.setEnabled(false);
        btnPop3.setEnabled(false);
        btnImap.setEnabled(false);
        btnLogout.setEnabled(false);
    }

    private void openSmtpClient() {
        JOptionPane.showMessageDialog(this,
                "Connexion SMTP (REST)\nUtilisateur : " + loggedUser +
                        "\n\nUtilisez telnet localhost 25\nMAIL FROM:<" + loggedUser + "@example.com>",
                "SMTP - " + loggedUser, JOptionPane.INFORMATION_MESSAGE);
    }

    private void openPop3Client() {
        new Thread(() -> {
            try {
                java.net.Socket s = new java.net.Socket("localhost", 110);
                java.io.BufferedReader in = new java.io.BufferedReader(
                        new java.io.InputStreamReader(s.getInputStream()));
                java.io.PrintWriter out = new java.io.PrintWriter(s.getOutputStream(), true);

                StringBuilder sb = new StringBuilder();
                sb.append(in.readLine()).append("\n");    // +OK POP3 ready
                out.println("USER " + loggedUser);
                sb.append("USER " + loggedUser).append("\n");
                sb.append(in.readLine()).append("\n");    // +OK User accepted
                out.println("PASS " + loggedPass);
                sb.append("PASS ******").append("\n");
                String passResp = in.readLine();
                sb.append(passResp).append("\n");

                if (passResp.startsWith("+OK")) {
                    out.println("STAT");
                    sb.append("STAT\n").append(in.readLine()).append("\n");
                }
                out.println("QUIT");
                sb.append(in.readLine());
                s.close();

                String result = sb.toString();
                SwingUtilities.invokeLater(() ->
                        JOptionPane.showMessageDialog(this, result,
                                "POP3 - " + loggedUser, JOptionPane.INFORMATION_MESSAGE));
            } catch (Exception e) {
                SwingUtilities.invokeLater(() ->
                        JOptionPane.showMessageDialog(this, "Erreur POP3 : " + e.getMessage()));
            }
        }).start();
    }

    private void openImapClient() {
        new Thread(() -> {
            try {
                java.net.Socket s = new java.net.Socket("localhost", 1430);
                java.io.BufferedReader in = new java.io.BufferedReader(
                        new java.io.InputStreamReader(s.getInputStream()));
                java.io.PrintWriter out = new java.io.PrintWriter(s.getOutputStream(), true);

                StringBuilder sb = new StringBuilder();
                sb.append(in.readLine()).append("\n");    // * OK IMAP4rev1
                out.println("A1 LOGIN " + loggedUser + " " + loggedPass);
                sb.append("A1 LOGIN " + loggedUser + " ******\n");
                String loginResp = in.readLine();
                sb.append(loginResp).append("\n");

                if (loginResp.contains("OK")) {
                    out.println("A2 SELECT INBOX");
                    sb.append("A2 SELECT INBOX\n");
                    String line;
                    while ((line = in.readLine()) != null) {
                        sb.append(line).append("\n");
                        if (line.startsWith("A2")) break;
                    }
                }
                out.println("A3 LOGOUT");
                sb.append(in.readLine()).append("\n");
                s.close();

                String result = sb.toString();
                SwingUtilities.invokeLater(() ->
                        JOptionPane.showMessageDialog(this, result,
                                "IMAP - " + loggedUser, JOptionPane.INFORMATION_MESSAGE));
            } catch (Exception e) {
                SwingUtilities.invokeLater(() ->
                        JOptionPane.showMessageDialog(this, "Erreur IMAP : " + e.getMessage()));
            }
        }).start();
    }

    private JLabel label(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(Color.WHITE);
        l.setFont(new Font("Monospaced", Font.PLAIN, 13));
        return l;
    }

    private JButton makeButton(String text, Color bg) {
        JButton b = new JButton(text);
        b.setBackground(bg); b.setForeground(Color.WHITE);
        b.setFont(new Font("SansSerif", Font.BOLD, 12));
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createEmptyBorder(8,12,8,12));
        return b;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MailClientGUI().setVisible(true));
    }
}