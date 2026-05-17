package org.example.rmi;

import javax.swing.*;
import java.awt.*;
import java.rmi.Naming;
import java.rmi.RemoteException;
import java.util.List;

public class RMIAdminClient extends JFrame {
    private AuthenticationService authService;
    private DefaultListModel<String> userListModel;
    private JList<String> userList;

    public RMIAdminClient() {
        super("Admin Client - RMI Authentication");

        try {
            authService = (AuthenticationService) Naming.lookup("rmi://localhost:1099/AuthenticationService");
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Could not connect to RMI server: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }

        initializeUI();
        refreshUserList();
    }

    private void initializeUI() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(400, 300);
        setLayout(new BorderLayout());

        userListModel = new DefaultListModel<>();
        userList = new JList<>(userListModel);
        add(new JScrollPane(userList), BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel();
        JButton btnAdd = new JButton("Add User");
        JButton btnUpdate = new JButton("Update User");
        JButton btnDelete = new JButton("Delete User");
        JButton btnRefresh = new JButton("Refresh");

        buttonPanel.add(btnAdd);
        buttonPanel.add(btnUpdate);
        buttonPanel.add(btnDelete);
        buttonPanel.add(btnRefresh);

        add(buttonPanel, BorderLayout.SOUTH);

        btnAdd.addActionListener(e -> addUser());
        btnUpdate.addActionListener(e -> updateUser());
        btnDelete.addActionListener(e -> deleteUser());
        btnRefresh.addActionListener(e -> refreshUserList());
    }

    private void refreshUserList() {
        try {
            List<String> users = authService.listUsers();
            userListModel.clear();
            for (String u : users) {
                userListModel.addElement(u);
            }
        } catch (RemoteException ex) {
            JOptionPane.showMessageDialog(this, "Error fetching users: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void addUser() {
        JTextField fUsername = new JTextField();
        JPasswordField fPassword = new JPasswordField();
        JTextField fEmail = new JTextField();

        Object[] message = {
                "Username:", fUsername,
                "Password:", fPassword,
                "Email:", fEmail
        };

        int option = JOptionPane.showConfirmDialog(this, message, "Add User", JOptionPane.OK_CANCEL_OPTION);
        if (option == JOptionPane.OK_OPTION) {
            try {
                boolean success = authService.createUser(fUsername.getText(), new String(fPassword.getPassword()), fEmail.getText());
                if (success) {
                    JOptionPane.showMessageDialog(this, "User created successfully!");
                    refreshUserList();
                } else {
                    JOptionPane.showMessageDialog(this, "User already exists or creation failed.", "Error", JOptionPane.ERROR_MESSAGE);
                }
            } catch (RemoteException ex) {
                JOptionPane.showMessageDialog(this, "RMI Error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void updateUser() {
        String selected = userList.getSelectedValue();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Please select a user to update.");
            return;
        }

        JPasswordField fPassword = new JPasswordField();
        JTextField fEmail = new JTextField();

        Object[] message = {
                "Updating User: " + selected,
                "New Password:", fPassword,
                "New Email:", fEmail
        };

        int option = JOptionPane.showConfirmDialog(this, message, "Update User", JOptionPane.OK_CANCEL_OPTION);
        if (option == JOptionPane.OK_OPTION) {
            try {
                boolean success = authService.updateUser(selected, new String(fPassword.getPassword()), fEmail.getText());
                if (success) {
                    JOptionPane.showMessageDialog(this, "User updated successfully!");
                    refreshUserList();
                } else {
                    JOptionPane.showMessageDialog(this, "Update failed.", "Error", JOptionPane.ERROR_MESSAGE);
                }
            } catch (RemoteException ex) {
                JOptionPane.showMessageDialog(this, "RMI Error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void deleteUser() {
        String selected = userList.getSelectedValue();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Please select a user to delete.");
            return;
        }

        int option = JOptionPane.showConfirmDialog(this, "Are you sure you want to delete user '" + selected + "'?", "Confirm Deletion", JOptionPane.YES_NO_OPTION);
        if (option == JOptionPane.YES_OPTION) {
            try {
                boolean success = authService.deleteUser(selected);
                if (success) {
                    JOptionPane.showMessageDialog(this, "User deleted successfully!");
                    refreshUserList();
                } else {
                    JOptionPane.showMessageDialog(this, "Deletion failed.", "Error", JOptionPane.ERROR_MESSAGE);
                }
            } catch (RemoteException ex) {
                JOptionPane.showMessageDialog(this, "RMI Error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            new RMIAdminClient().setVisible(true);
        });
    }
}
