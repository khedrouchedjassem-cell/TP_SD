package org.example.rmi;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class AuthenticationServiceImpl extends UnicastRemoteObject implements AuthenticationService {
    private static final String FILE_PATH = "users.json";
    private JSONArray usersArray;

    public AuthenticationServiceImpl() throws RemoteException {
        super();
        loadUsers();
    }

    private synchronized void loadUsers() {
        try {
            File f = new File(FILE_PATH);
            if (!f.exists()) {
                usersArray = new JSONArray();
                saveUsers();
            } else {
                String content = new String(Files.readAllBytes(Paths.get(FILE_PATH)));
                usersArray = new JSONArray(content);
            }
        } catch (Exception e) {
            e.printStackTrace();
            usersArray = new JSONArray();
        }
    }

    private synchronized void saveUsers() {
        try {
            Files.write(Paths.get(FILE_PATH), usersArray.toString(4).getBytes());
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    @Override
    public boolean authenticate(String username, String password) throws RemoteException {
        loadUsers();
        for (int i = 0; i < usersArray.length(); i++) {
            JSONObject user = usersArray.getJSONObject(i);
            if (user.optString("username").equals(username) && user.optString("password").equals(password)) {
                System.out.println("RMI: Accepted auth for " + username);
                return true;
            }
        }
        System.out.println("RMI: Rejected auth for " + username);
        return false;
    }

    @Override
    public boolean createUser(String username, String password, String email) throws RemoteException {
        loadUsers();
        if (userExists(username)) return false;

        JSONObject newUser = new JSONObject();
        newUser.put("username", username);
        newUser.put("password", password);
        newUser.put("email", email);
        newUser.put("createdAt", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));

        usersArray.put(newUser);
        saveUsers();
        System.out.println("RMI: Created user " + username);
        return true;
    }

    @Override
    public boolean updateUser(String username, String newPassword, String newEmail) throws RemoteException {
        loadUsers();
        for (int i = 0; i < usersArray.length(); i++) {
            JSONObject user = usersArray.getJSONObject(i);
            if (user.optString("username").equals(username)) {
                user.put("password", newPassword);
                user.put("email", newEmail);
                saveUsers();
                System.out.println("RMI: Updated user " + username);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean deleteUser(String username) throws RemoteException {
        loadUsers();
        for (int i = 0; i < usersArray.length(); i++) {
            JSONObject user = usersArray.getJSONObject(i);
            if (user.optString("username").equals(username)) {
                usersArray.remove(i);
                saveUsers();
                System.out.println("RMI: Deleted user " + username);
                return true;
            }
        }
        return false;
    }

    @Override
    public List<String> listUsers() throws RemoteException {
        loadUsers();
        List<String> list = new ArrayList<>();
        for (int i = 0; i < usersArray.length(); i++) {
            list.add(usersArray.getJSONObject(i).optString("username"));
        }
        return list;
    }

    @Override
    public boolean userExists(String username) throws RemoteException {
        loadUsers();
        for (int i = 0; i < usersArray.length(); i++) {
            if (usersArray.getJSONObject(i).optString("username").equals(username)) {
                return true;
            }
        }
        return false;
    }
}
