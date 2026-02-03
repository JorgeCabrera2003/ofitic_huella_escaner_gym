package com.zkteco.biometric;

import java.sql.*;
import java.util.ArrayList;

public class Database {
    private static final String DB_URL = "jdbc:mysql://localhost:3306/ofitic_gym";
    private static final String USER = "root";
    private static final String PASS = "";

    public static void connectDatabase() {
        try (Connection conn = DriverManager.getConnection(DB_URL, USER, PASS)) {
            if (conn != null) {
                DatabaseMetaData meta = conn.getMetaData();

                Statement createtable = conn.createStatement();
                String query = "CREATE TABLE IF NOT EXISTS fingerprints ("
                        + "id INTEGER PRIMARY KEY AUTO_INCREMENT,"
                        + "fingerprint BLOB NOT NULL,"
                        + "fid INTEGER NOT NULL,"
                        + "cedula VARCHAR(255) NOT NULL,"
                        + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                        + "FOREIGN KEY (cedula) REFERENCES personals(cedula))";
                createtable.execute(query);

                System.out.println("Base de datos conectada correctamente.");
            }
        } catch (SQLException e) {
            System.out.println(e.getMessage());
        }
    }

    public static boolean checkPersonExists(String cedula) {
        String query = "SELECT 1 FROM personals WHERE cedula = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL, USER, PASS);
             PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setString(1, cedula);
            ResultSet rs = pstmt.executeQuery();
            return rs.next();
        } catch (SQLException e) {
            System.out.println(e.getMessage());
            return false;
        }
    }

    public static boolean checkFingerprintExists(String cedula) {
        String query = "SELECT 1 FROM fingerprints WHERE cedula = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL, USER, PASS);
             PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setString(1, cedula);
            ResultSet rs = pstmt.executeQuery();
            return rs.next();
        } catch (SQLException e) {
            System.out.println(e.getMessage());
            return false;
        }
    }

    public static void insertFingerprint(byte[] fingerprint, int fid, String cedula) {
        String query = "INSERT INTO fingerprints (fingerprint, fid, cedula) VALUES (?, ?, ?)";
        try (Connection conn = DriverManager.getConnection(DB_URL, USER, PASS);
             PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setBytes(1, fingerprint);
            pstmt.setInt(2, fid);
            pstmt.setString(3, cedula);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.out.println(e.getMessage());
        }
    }

    public static ArrayList<String> getPersonalInfo(String cedula) {
        ArrayList<String> info = new ArrayList<>();
        String query = "SELECT nombre, apellido FROM personals WHERE cedula = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL, USER, PASS);
             PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setString(1, cedula);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                info.add(rs.getString("nombre"));
                info.add(rs.getString("apellido"));
            }
        } catch (SQLException e) {
            System.out.println(e.getMessage());
        }
        return info;
    }

    public static ArrayList<byte[]> getAllFingerprints() {
        ArrayList<byte[]> fingerprints = new ArrayList<>();
        String query = "SELECT fingerprint FROM fingerprints";
        try (Connection conn = DriverManager.getConnection(DB_URL, USER, PASS);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {
            while (rs.next()) {
                fingerprints.add(rs.getBytes("fingerprint"));
            }
        } catch (SQLException e) {
            System.out.println(e.getMessage());
        }
        return fingerprints;
    }

    public static String getCedulaByFingerprint(byte[] template) {
        String query = "SELECT cedula FROM fingerprints WHERE fingerprint = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL, USER, PASS);
             PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setBytes(1, template);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return rs.getString("cedula");
            }
        } catch (SQLException e) {
            System.out.println(e.getMessage());
        }
        return null;
    }
}