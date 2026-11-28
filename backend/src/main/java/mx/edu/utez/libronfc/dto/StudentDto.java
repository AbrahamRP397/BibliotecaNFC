package mx.edu.utez.libronfc.dto;

public record StudentDto(
        long id,
        String matricula,
        String fullName,
        boolean active,
        int activeLoanCount,
        long createdAtMillis
) { }
