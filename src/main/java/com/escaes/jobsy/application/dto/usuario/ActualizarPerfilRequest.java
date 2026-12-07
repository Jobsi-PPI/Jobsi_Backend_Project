package com.escaes.jobsy.application.dto.usuario;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import static com.escaes.jobsy.application.validacion.ReglasValidacion.*;

/*
 * Datos que el usuario puede cambiar de su propio perfil. A propósito NO incluye documento,
 * correo, rol, bloqueo, valoración ni clave: esos campos no se autogestionan por aquí.
 */
public record ActualizarPerfilRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(min = NOMBRE_MIN, max = NOMBRE_MAX, message = "El nombre debe tener entre {min} y {max} caracteres")
        @Pattern(regexp = PATRON_NOMBRE, message = "El nombre " + MENSAJE_NOMBRE)
        String nombre,

        @NotBlank(message = "El primer apellido es obligatorio")
        @Size(min = NOMBRE_MIN, max = NOMBRE_MAX, message = "El primer apellido debe tener entre {min} y {max} caracteres")
        @Pattern(regexp = PATRON_NOMBRE, message = "El primer apellido " + MENSAJE_NOMBRE)
        String primerApellido,

        // Opcional (null o ""): si se envía con contenido, aplica la misma regla que el primer apellido
        @Size(max = NOMBRE_MAX, message = "El segundo apellido debe tener máximo {max} caracteres")
        @Pattern(regexp = PATRON_NOMBRE_OPCIONAL,
                message = "El segundo apellido debe tener al menos 2 caracteres y " + MENSAJE_NOMBRE)
        String segundoApellido,

        @NotBlank(message = "El teléfono es obligatorio")
        @Pattern(regexp = PATRON_TELEFONO, message = "El teléfono debe ser un celular de 10 dígitos que empiece por 3")
        String telefono,

        @NotBlank(message = "El género es obligatorio")
        String genero
) {}
