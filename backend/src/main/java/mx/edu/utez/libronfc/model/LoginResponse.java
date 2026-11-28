package mx.edu.utez.libronfc.model;

public record LoginResponse(String userId, String role, boolean authenticated) { }
