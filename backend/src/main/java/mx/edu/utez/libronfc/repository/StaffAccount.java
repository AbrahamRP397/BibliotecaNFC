package mx.edu.utez.libronfc.repository;

public record StaffAccount(long id, String username, String fullName, String passwordHash, String role,
                           boolean active, long createdAtMillis) { }
