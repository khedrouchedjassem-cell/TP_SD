package org.example.rest;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * GUI Swing pour le serveur REST API.
 * Permet de démarrer/arrêter le serveur et de visualiser les logs.
 */
public class RestApiServerGUI extends JFrame {

    // ── Composants ─────────────────────────────────────────────
    private final JTextArea    logArea   = new JTextArea();
    private final JButton      btnStart  = new JButton("▶  Démarrer");
    private final JButton      btnStop   = new JButton("■  Arrêter");
    private final JLabel       lblStatus = new JLabel("● Arrêté");

    private RestApiServer server;
    private boolean running = false;

    public RestApiServerGUI() {
        super("REST API Server – Port 8080");
        buildUI();
        redirectSystemOut();
    }

    private void buildUI() {
        setSize(700, 500);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        getContentPane().setBackground(new Color(28, 30, 38));

        // ── Header ─────────────────────────────────────────────
        JPanel header = new JPanel(new BorderLayout(10, 0));
        header.setBackground(new Color(40, 42, 54));
        header.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));

        JLabel title = new JLabel("⚡ REST API Server");
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        title.setForeground(new Color(189, 147, 249));

        lblStatus.setFont(new Font("Segoe UI", Font.BOLD, 13));
        lblStatus.setForeground(new Color(241, 97, 107));

        header.add(title,     BorderLayout.WEST);
        header.add(lblStatus, BorderLayout.EAST);

        // ── Buttons ────────────────────────────────────────────
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        btnPanel.setBackground(new Color(40, 42, 54));
        style(btnStart, new Color(80, 200, 120));
        style(btnStop,  new Color(241, 97,  107));
        btnStop.setEnabled(false);
        btnPanel.add(btnStart);
        btnPanel.add(btnStop);

        // ── Log area ───────────────────────────────────────────
        logArea.setEditable(false);
        logArea.setBackground(new Color(28, 30, 38));
        logArea.setForeground(new Color(248, 248, 242));
        logArea.setFont(new Font("Consolas", Font.PLAIN, 12));
        logArea.setMargin(new Insets(8, 8, 8, 8));
        JScrollPane scroll = new JScrollPane(logArea);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(68, 71, 90)));

        // ── Info panel ─────────────────────────────────────────
        JPanel infoPanel = new JPanel(new GridLayout(1, 4, 4, 0));
        infoPanel.setBackground(new Color(40, 42, 54));
        infoPanel.setBorder(BorderFactory.createEmptyBorder(4, 16, 8, 16));
        for (String lbl : new String[]{"Port : 8080", "DB : messagerie_db", "User : root", "Tables : 4"}) {
            JLabel l = new JLabel(lbl, SwingConstants.CENTER);
            l.setForeground(new Color(174, 185, 210));
            l.setFont(new Font("Segoe UI", Font.PLAIN, 11));
            infoPanel.add(l);
        }

        // ── Layout ─────────────────────────────────────────────
        JPanel top = new JPanel(new BorderLayout());
        top.add(header,   BorderLayout.NORTH);
        top.add(btnPanel, BorderLayout.CENTER);
        top.add(infoPanel,BorderLayout.SOUTH);

        add(top,    BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);

        // ── Actions ────────────────────────────────────────────
        btnStart.addActionListener(e -> startServer());
        btnStop.addActionListener(e -> stopServer());

        setVisible(true);
    }

    private void style(JButton btn, Color bg) {
        btn.setBackground(bg);
        btn.setForeground(Color.WHITE);
        btn.setFocusPainted(false);
        btn.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btn.setBorder(BorderFactory.createEmptyBorder(6, 18, 6, 18));
    }

    /** Redirige System.out et System.err vers le logArea. */
    private void redirectSystemOut() {
        java.io.PrintStream ps = new java.io.PrintStream(System.out) {
            @Override public void println(String x) {
                super.println(x); appendLog(x);
            }
            @Override public void print(String x) {
                super.print(x);
            }
        };
        System.setOut(ps);
        System.setErr(ps);
    }

    private void appendLog(String msg) {
        String ts = new SimpleDateFormat("HH:mm:ss").format(new Date());
        SwingUtilities.invokeLater(() -> {
            logArea.append("[" + ts + "] " + msg + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    private void startServer() {
        if (running) return;
        new Thread(() -> {
            try {
                server = new RestApiServer();
                server.start();
                running = true;
                SwingUtilities.invokeLater(() -> {
                    btnStart.setEnabled(false);
                    btnStop.setEnabled(true);
                    lblStatus.setText("● En cours");
                    lblStatus.setForeground(new Color(80, 200, 120));
                });
            } catch (IOException ex) {
                appendLog("ERREUR démarrage : " + ex.getMessage());
            }
        }, "rest-api-start").start();
    }

    private void stopServer() {
        if (!running) return;
        new Thread(() -> {
            if (server != null) server.stop();
            running = false;
            SwingUtilities.invokeLater(() -> {
                btnStart.setEnabled(true);
                btnStop.setEnabled(false);
                lblStatus.setText("● Arrêté");
                lblStatus.setForeground(new Color(241, 97, 107));
                appendLog("Serveur REST arrêté.");
            });
        }, "rest-api-stop").start();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(RestApiServerGUI::new);
    }
}
