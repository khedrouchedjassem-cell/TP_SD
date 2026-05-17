package org.example;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import org.example.rest.RestApiClient;
import org.json.JSONArray;
import org.json.JSONObject;

public class AuthAdminGUI extends JFrame {

    private DefaultTableModel tableModel;
    private JTable userTable;
    private JTextField txtUsername, txtPassword, txtHost;
    private JLabel statusLabel;

    public AuthAdminGUI() {
        setTitle("Administration REST - Gestion des utilisateurs");
        setSize(700, 500);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        initComponents();
        loadUsers(); // Load on start
    }

    private void initComponents() {
        JPanel main = new JPanel(new BorderLayout(10, 10));
        main.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        main.setBackground(new Color(30, 30, 30));

        // ── Connexion Status ───────────────────────────────────────────────────
        JPanel connPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        connPanel.setBackground(new Color(40, 40, 40));
        connPanel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        connPanel.add(label("API REST :"));
        txtHost = new JTextField("http://localhost:8080", 18);
        txtHost.setEditable(false); // For now hardcoded or informational
        connPanel.add(txtHost);
        
        statusLabel = new JLabel("● Prêt");
        statusLabel.setForeground(new Color(80, 200, 80));
        statusLabel.setFont(new Font("Monospaced", Font.BOLD, 13));
        connPanel.add(statusLabel);
        main.add(connPanel, BorderLayout.NORTH);

        // ── Table users ───────────────────────────────────────────────────────
        tableModel = new DefaultTableModel(new String[]{"Nom d'utilisateur"}, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        userTable = new JTable(tableModel);
        userTable.setBackground(new Color(20, 20, 20));
        userTable.setForeground(Color.WHITE);
        userTable.setFont(new Font("Monospaced", Font.PLAIN, 13));
        userTable.setRowHeight(25);
        userTable.getTableHeader().setBackground(new Color(60, 60, 60));
        userTable.getTableHeader().setForeground(Color.WHITE);
        JScrollPane scroll = new JScrollPane(userTable);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(80, 80, 80)));
        main.add(scroll, BorderLayout.CENTER);

        // ── Formulaire + boutons ──────────────────────────────────────────────
        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBackground(new Color(40, 40, 40));
        formPanel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridx = 0; gbc.gridy = 0; formPanel.add(label("Utilisateur :"), gbc);
        gbc.gridx = 1; txtUsername = new JTextField(15); formPanel.add(txtUsername, gbc);

        gbc.gridx = 0; gbc.gridy = 1; formPanel.add(label("Mot de passe :"), gbc);
        gbc.gridx = 1; txtPassword = new JTextField(15); formPanel.add(txtPassword, gbc);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        btnPanel.setBackground(new Color(40, 40, 40));

        JButton btnAdd    = makeButton("Ajouter",    new Color(50, 150, 50));
        JButton btnUpdate = makeButton("Modifier",   new Color(150, 120, 0));
        JButton btnDelete = makeButton("Supprimer",  new Color(150, 50, 50));
        JButton btnRefresh= makeButton("Rafraîchir", new Color(80, 80, 80));

        btnAdd.addActionListener(e -> addUser());
        btnUpdate.addActionListener(e -> updateUser());
        btnDelete.addActionListener(e -> deleteUser());
        btnRefresh.addActionListener(e -> loadUsers());

        btnPanel.add(btnAdd);
        btnPanel.add(btnUpdate);
        btnPanel.add(btnDelete);
        btnPanel.add(btnRefresh);

        gbc.gridx = 0; gbc.gridy = 2; gbc.gridwidth = 2;
        formPanel.add(btnPanel, gbc);
        main.add(formPanel, BorderLayout.SOUTH);
        add(main);

        // Sélection dans la table → remplit le champ username
        userTable.getSelectionModel().addListSelectionListener(e -> {
            int row = userTable.getSelectedRow();
            if (row >= 0) txtUsername.setText((String) tableModel.getValueAt(row, 0));
        });
    }

    private void loadUsers() {
        try {
            JSONArray arr = RestApiClient.listUsers();
            tableModel.setRowCount(0);
            for (int i = 0; i < arr.length(); i++) {
                tableModel.addRow(new Object[]{arr.getString(i)});
            }
            statusLabel.setText("● Connecté");
            statusLabel.setForeground(new Color(80, 200, 80));
        } catch (Exception e) {
            statusLabel.setText("● Erreur API");
            statusLabel.setForeground(new Color(200, 80, 80));
            showError(e);
        }
    }

    private void addUser() {
        String user = txtUsername.getText().trim();
        String pass = txtPassword.getText().trim();
        if (user.isEmpty() || pass.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Remplissez les deux champs."); return;
        }
        try {
            boolean ok = RestApiClient.createUser(user, pass);
            if (ok) {
                JOptionPane.showMessageDialog(this, "Utilisateur '" + user + "' créé.");
                loadUsers();
            } else {
                JOptionPane.showMessageDialog(this,
                        "Utilisateur déjà existant.", "Erreur", JOptionPane.WARNING_MESSAGE);
            }
        } catch (Exception e) { showError(e); }
    }

    private void updateUser() {
        String user = txtUsername.getText().trim();
        String pass = txtPassword.getText().trim();
        if (user.isEmpty() || pass.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Remplissez les deux champs."); return;
        }
        try {
            boolean ok = RestApiClient.updateUser(user, pass);
            if (ok) {
                JOptionPane.showMessageDialog(this, "Mot de passe de '" + user + "' mis à jour.");
                loadUsers();
            } else {
                JOptionPane.showMessageDialog(this,
                        "Utilisateur introuvable.", "Erreur", JOptionPane.WARNING_MESSAGE);
            }
        } catch (Exception e) { showError(e); }
    }

    private void deleteUser() {
        String user = txtUsername.getText().trim();
        if (user.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Sélectionnez un utilisateur."); return;
        }
        int confirm = JOptionPane.showConfirmDialog(this,
                "Supprimer '" + user + "' ?", "Confirmation", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) return;
        try {
            boolean ok = RestApiClient.deleteUser(user);
            if (ok) {
                JOptionPane.showMessageDialog(this, "Utilisateur '" + user + "' supprimé.");
                loadUsers();
            } else {
                JOptionPane.showMessageDialog(this,
                        "Utilisateur introuvable.", "Erreur", JOptionPane.WARNING_MESSAGE);
            }
        } catch (Exception e) { showError(e); }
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
        b.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        return b;
    }

    private void showError(Exception e) {
        JOptionPane.showMessageDialog(this,
                "Erreur : " + e.getMessage(), "Erreur", JOptionPane.ERROR_MESSAGE);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new AuthAdminGUI().setVisible(true));
    }
}