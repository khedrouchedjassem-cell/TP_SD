package org.example;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class AuthServer {
    public static final int RMI_PORT = 1099;

    public static void main(String[] args) {
        try {
            AuthServiceImpl service = new AuthServiceImpl();
            Registry registry = LocateRegistry.createRegistry(RMI_PORT);
            registry.rebind("IAuthService", service);
            System.out.println("Serveur RMI démarré sur le port " + RMI_PORT);
            System.out.println("Service 'IAuthService' enregistré.");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}