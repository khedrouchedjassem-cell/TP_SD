package org.example.rmi;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

public interface AuthenticationService extends Remote {
    boolean authenticate(String username, String password) throws RemoteException;
    boolean createUser(String username, String password, String email) throws RemoteException;
    boolean updateUser(String username, String newPassword, String newEmail) throws RemoteException;
    boolean deleteUser(String username) throws RemoteException;
    List<String> listUsers() throws RemoteException;
    boolean userExists(String username) throws RemoteException;
}
