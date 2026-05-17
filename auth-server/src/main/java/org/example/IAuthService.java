package org.example;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

public interface IAuthService extends Remote {
    String login(String username, String password) throws RemoteException;
    void logout(String token) throws RemoteException;
    boolean verifyToken(String token) throws RemoteException;
    String getUserFromToken(String token) throws RemoteException;
    boolean createUser(String username, String password) throws RemoteException;
    boolean updateUser(String username, String newPassword) throws RemoteException;
    boolean deleteUser(String username) throws RemoteException;
    List<String> listUsers() throws RemoteException;
    boolean userExists(String username) throws RemoteException;
}