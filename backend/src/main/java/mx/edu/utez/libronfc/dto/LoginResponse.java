package mx.edu.utez.libronfc.dto;

public record LoginResponse(String userId, String role, boolean authenticated) { }
