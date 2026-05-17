package org.example.rmi;

import java.rmi.Naming;
import java.rmi.registry.LocateRegistry;

public class RMIAuthenticationServer {
    public static void main(String[] args) {
        try {
            // Create the RMI registry on port 1099
            LocateRegistry.createRegistry(1099);
            System.out.println("RMI registry ready.");

            // Instantiate and bind the service
            AuthenticationService authService = new AuthenticationServiceImpl();
            Naming.rebind("rmi://localhost:1099/AuthenticationService", authService);
            
            System.out.println("AuthenticationService is registered and ready.");
        } catch (Exception e) {
            System.err.println("RMIAuthenticationServer exception:");
            e.printStackTrace();
        }
    }
}
