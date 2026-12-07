package com.escaes.jobsy.application.dto.usuario;

import jakarta.validation.constraints.NotBlank;

public record EliminarCuentaRequest(
        @NotBlank(message = "La contraseña es obligatoria para eliminar la cuenta")
        String contrasena
) {}
