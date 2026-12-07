package com.escaes.jobsy.application.usecase.usuario;

import com.escaes.jobsy.application.dto.usuario.ActualizarPerfilRequest;
import com.escaes.jobsy.application.dto.usuario.CambiarContrasenaRequest;
import com.escaes.jobsy.application.validacion.PoliticaClave;
import com.escaes.jobsy.application.validacion.ReglasValidacion;
import com.escaes.jobsy.domain.model.Genero;
import com.escaes.jobsy.domain.model.Usuario;
import com.escaes.jobsy.domain.repository.GeneroRepository;
import com.escaes.jobsy.domain.repository.SolicitudRepository;
import com.escaes.jobsy.domain.repository.TokenRecuperacionRepository;
import com.escaes.jobsy.domain.repository.TrabajoRepository;
import com.escaes.jobsy.domain.repository.UsuarioRepository;
import com.escaes.jobsy.infraestructure.rest.exception.BusinessExceptions;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * Autogestión de la cuenta por el propio usuario. Todos los métodos reciben el correo del
 * token (Authentication#getName), nunca un documento enviado por el cliente: así nadie puede
 * actuar sobre la cuenta de otro. Rol, bloqueo, valoración, documento y correo se conservan
 * siempre del registro guardado. Las operaciones del panel ADMIN siguen en GestionUsuariosUseCase.
 */
@Service
@RequiredArgsConstructor
public class AutogestionUsuarioUseCase {

    private static final String ROL_ADMIN = "ADMIN";

    private final UsuarioRepository usuarioRepository;

    private final GeneroRepository generoRepository;

    private final TrabajoRepository trabajoRepository;

    private final SolicitudRepository solicitudRepository;

    private final TokenRecuperacionRepository tokenRecuperacionRepository;

    private final PasswordEncoder passwordEncoder;

    public Usuario actualizarPerfil(String correo, ActualizarPerfilRequest request) {
        if (request == null) {
            throw new BusinessExceptions.BadRequestException("Los datos del perfil son obligatorios");
        }
        Usuario actual = obtenerUsuario(correo);

        validarNombre(request.nombre(), "El nombre");
        validarNombre(request.primerApellido(), "El primer apellido");
        String segundoApellido = request.segundoApellido() == null || request.segundoApellido().isBlank()
                ? null : request.segundoApellido();
        if (segundoApellido != null) {
            validarNombre(segundoApellido, "El segundo apellido");
        }
        if (request.telefono() == null || !request.telefono().matches(ReglasValidacion.PATRON_TELEFONO)) {
            throw new BusinessExceptions.BadRequestException(
                    "El teléfono debe ser un celular de 10 dígitos que empiece por 3");
        }
        // El teléfono es único: solo hay conflicto si lo tiene OTRO usuario
        usuarioRepository.findByTelefono(request.telefono())
                .filter(otro -> !otro.documento().equals(actual.documento()))
                .ifPresent(otro -> {
                    throw new BusinessExceptions.ConflictException(
                            "Ya existe un usuario con el teléfono proporcionado");
                });
        Genero genero = obtenerGenero(request.genero());

        Usuario actualizado = new Usuario(actual.documento(), request.nombre(), request.primerApellido(),
                segundoApellido, actual.correo(), actual.clave(), request.telefono(), actual.bloqueado(),
                actual.fechaNacimiento(), actual.valoracionConteo(), actual.valoracionPromedio(),
                genero, actual.rol(), actual.trabajos(), actual.trabajosRealizados());
        usuarioRepository.save(actualizado);
        return actualizado;
    }

    @Transactional
    public void cambiarContrasena(String correo, CambiarContrasenaRequest request) {
        if (request == null) {
            throw new BusinessExceptions.BadRequestException("Las contraseñas son obligatorias");
        }
        Usuario usuario = obtenerUsuario(correo);
        verificarClave(usuario, request.contrasenaActual(), "La contraseña actual no es correcta");

        PoliticaClave.validar(request.contrasenaNueva(), usuario.nombre(), usuario.correo());
        if (passwordEncoder.matches(request.contrasenaNueva(), usuario.clave())) {
            throw new BusinessExceptions.BadRequestException(
                    "La nueva contraseña debe ser distinta de la actual");
        }

        Usuario actualizado = new Usuario(usuario.documento(), usuario.nombre(), usuario.primerApellido(),
                usuario.segundoApellido(), usuario.correo(), passwordEncoder.encode(request.contrasenaNueva()),
                usuario.telefono(), usuario.bloqueado(), usuario.fechaNacimiento(), usuario.valoracionConteo(),
                usuario.valoracionPromedio(), usuario.genero(), usuario.rol(),
                usuario.trabajos(), usuario.trabajosRealizados());
        usuarioRepository.save(actualizado);
        // Un enlace de recuperación pendiente ya no debe poder pisar la clave recién cambiada
        tokenRecuperacionRepository.invalidarTokensDeUsuario(usuario.documento());
    }

    /*
     * Misma regla que el panel ADMIN: solo se elimina una cuenta sin historial. Borrarla con
     * trabajos o postulaciones eliminaría ese historial en cascada para las otras partes.
     */
    @Transactional
    public void eliminarCuenta(String correo, String contrasena) {
        Usuario usuario = obtenerUsuario(correo);
        verificarClave(usuario, contrasena, "La contraseña no es correcta");

        if (usuario.rol() != null && ROL_ADMIN.equalsIgnoreCase(usuario.rol().nombre())) {
            throw new BusinessExceptions.ConflictException(
                    "Un administrador no puede eliminar su propia cuenta; pídelo a otro administrador");
        }
        if (trabajoRepository.contarPorUsuario(usuario.documento()) > 0
                || solicitudRepository.contarPorUsuario(usuario.documento()) > 0) {
            throw new BusinessExceptions.ConflictException(
                    "Tu cuenta tiene trabajos o postulaciones registradas y no se puede eliminar");
        }
        tokenRecuperacionRepository.invalidarTokensDeUsuario(usuario.documento());
        usuarioRepository.deleteById(usuario.documento());
    }

    private Usuario obtenerUsuario(String correo) {
        if (correo == null || correo.isBlank()) {
            throw new BusinessExceptions.NotFoundException("Usuario no encontrado");
        }
        return usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new BusinessExceptions.NotFoundException("Usuario no encontrado"));
    }

    private void verificarClave(Usuario usuario, String clave, String mensaje) {
        if (clave == null || clave.isEmpty() || !passwordEncoder.matches(clave, usuario.clave())) {
            throw new BusinessExceptions.BadRequestException(mensaje);
        }
    }

    private Genero obtenerGenero(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            throw new BusinessExceptions.BadRequestException("El género es obligatorio");
        }
        return generoRepository.findByNombre(nombre)
                .orElseThrow(() -> new BusinessExceptions.NotFoundException("Género no encontrado: " + nombre));
    }

    private static void validarNombre(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw new BusinessExceptions.BadRequestException(campo + " es obligatorio");
        }
        if (valor.length() < ReglasValidacion.NOMBRE_MIN || valor.length() > ReglasValidacion.NOMBRE_MAX) {
            throw new BusinessExceptions.BadRequestException(campo + " debe tener entre "
                    + ReglasValidacion.NOMBRE_MIN + " y " + ReglasValidacion.NOMBRE_MAX + " caracteres");
        }
        if (!valor.matches(ReglasValidacion.PATRON_NOMBRE)) {
            throw new BusinessExceptions.BadRequestException(campo + " " + ReglasValidacion.MENSAJE_NOMBRE);
        }
    }
}
