package mx.edu.utez.libronfc.dto;

public record StaffDto(long id, String username, String fullName, String role, boolean active, long createdAtMillis) { }
