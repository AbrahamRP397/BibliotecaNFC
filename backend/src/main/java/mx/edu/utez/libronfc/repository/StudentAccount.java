package mx.edu.utez.libronfc.repository;

public record StudentAccount(String matricula, String passwordHash, boolean active) { }
