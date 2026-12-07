package com.escaes.jobsy.application.dto.usuario;

import jakarta.validation.constraints.NotBlank;

/* La política de la clave nueva se valida en AutogestionUsuarioUseCase con PoliticaClave. */
public record CambiarContrasenaRequest(
        @NotBlank(message = "La contraseña actual es obligatoria")
        String contrasenaActual,

        @NotBlank(message = "La nueva contraseña es obligatoria")
        String contrasenaNueva
) {}
