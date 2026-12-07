package com.escaes.jobsy.application.usecase.usuario;

import com.escaes.jobsy.application.dto.usuario.ActualizarPerfilRequest;
import com.escaes.jobsy.application.dto.usuario.CambiarContrasenaRequest;
import com.escaes.jobsy.domain.model.Genero;
import com.escaes.jobsy.domain.model.Rol;
import com.escaes.jobsy.domain.model.Usuario;
import com.escaes.jobsy.domain.repository.GeneroRepository;
import com.escaes.jobsy.domain.repository.SolicitudRepository;
import com.escaes.jobsy.domain.repository.TokenRecuperacionRepository;
import com.escaes.jobsy.domain.repository.TrabajoRepository;
import com.escaes.jobsy.domain.repository.UsuarioRepository;
import com.escaes.jobsy.infraestructure.rest.exception.BusinessExceptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AutogestionUsuarioUseCaseTest {

    private static final String CORREO = "ana@jobsi.test";
    private static final String CLAVE = "Segura.2026";

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private GeneroRepository generoRepository;

    @Mock
    private TrabajoRepository trabajoRepository;

    @Mock
    private SolicitudRepository solicitudRepository;

    @Mock
    private TokenRecuperacionRepository tokenRecuperacionRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private AutogestionUsuarioUseCase useCase;

    private Usuario ana;

    @BeforeEach
    void setUp() {
        useCase = new AutogestionUsuarioUseCase(usuarioRepository, generoRepository, trabajoRepository,
                solicitudRepository, tokenRecuperacionRepository, passwordEncoder);
        ana = usuario(1L, CORREO, "3000000000", "USER");
    }

    @Test
    void actualizarPerfilSoloCambiaLosCamposPermitidos() {
        Genero femenino = new Genero(2L, "FEMENINO");
        when(usuarioRepository.findByCorreo(CORREO)).thenReturn(Optional.of(ana));
        when(usuarioRepository.findByTelefono("3111111111")).thenReturn(Optional.empty());
        when(generoRepository.findByNombre("FEMENINO")).thenReturn(Optional.of(femenino));

        useCase.actualizarPerfil(CORREO,
                new ActualizarPerfilRequest("María", "Gómez", "", "3111111111", "FEMENINO"));

        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(guardado.capture());
        Usuario u = guardado.getValue();
        assertThat(u.nombre()).isEqualTo("María");
        assertThat(u.primerApellido()).isEqualTo("Gómez");
        assertThat(u.segundoApellido()).isNull();
        assertThat(u.telefono()).isEqualTo("3111111111");
        assertThat(u.genero()).isEqualTo(femenino);
        // Lo que no es autogestionable se conserva del registro guardado
        assertThat(u.documento()).isEqualTo(ana.documento());
        assertThat(u.correo()).isEqualTo(ana.correo());
        assertThat(u.clave()).isEqualTo(ana.clave());
        assertThat(u.rol()).isEqualTo(ana.rol());
        assertThat(u.bloqueado()).isEqualTo(ana.bloqueado());
        assertThat(u.valoracionPromedio()).isEqualTo(ana.valoracionPromedio());
    }

    @Test
    void conservarElPropioTelefonoNoEsConflicto() {
        when(usuarioRepository.findByCorreo(CORREO)).thenReturn(Optional.of(ana));
        when(usuarioRepository.findByTelefono("3000000000")).thenReturn(Optional.of(ana));
        when(generoRepository.findByNombre("OTRO")).thenReturn(Optional.of(ana.genero()));

        useCase.actualizarPerfil(CORREO, new ActualizarPerfilRequest("Ana", "Prueba", null, "3000000000", "OTRO"));

        verify(usuarioRepository).save(any(Usuario.class));
    }

    @Test
    void telefonoDeOtroUsuarioEsConflicto() {
        when(usuarioRepository.findByCorreo(CORREO)).thenReturn(Optional.of(ana));
        when(usuarioRepository.findByTelefono("3222222222"))
                .thenReturn(Optional.of(usuario(2L, "otro@jobsi.test", "3222222222", "USER")));

        assertThatThrownBy(() -> useCase.actualizarPerfil(CORREO,
                new ActualizarPerfilRequest("Ana", "Prueba", null, "3222222222", "OTRO")))
                .isInstanceOf(BusinessExceptions.ConflictException.class);
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void cambiarContrasenaGuardaElHashNuevoEInvalidaEnlaces() {
        when(usuarioRepository.findByCorreo(CORREO)).thenReturn(Optional.of(ana));

        useCase.cambiarContrasena(CORREO, new CambiarContrasenaRequest(CLAVE, "Distinta#2027"));

        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(guardado.capture());
        assertThat(passwordEncoder.matches("Distinta#2027", guardado.getValue().clave())).isTrue();
        verify(tokenRecuperacionRepository).invalidarTokensDeUsuario(1L);
    }

    @Test
    void contrasenaActualIncorrectaSeRechaza() {
        when(usuarioRepository.findByCorreo(CORREO)).thenReturn(Optional.of(ana));

        assertThatThrownBy(() -> useCase.cambiarContrasena(CORREO,
                new CambiarContrasenaRequest("Equivocada.1", "Distinta#2027")))
                .isInstanceOf(BusinessExceptions.BadRequestException.class)
                .hasMessageContaining("actual");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void nuevaContrasenaIgualALaActualSeRechaza() {
        when(usuarioRepository.findByCorreo(CORREO)).thenReturn(Optional.of(ana));

        assertThatThrownBy(() -> useCase.cambiarContrasena(CORREO, new CambiarContrasenaRequest(CLAVE, CLAVE)))
                .isInstanceOf(BusinessExceptions.BadRequestException.class)
                .hasMessageContaining("distinta");
    }

    @Test
    void nuevaContrasenaDebeCumplirLaPolitica() {
        when(usuarioRepository.findByCorreo(CORREO)).thenReturn(Optional.of(ana));

        assertThatThrownBy(() -> useCase.cambiarContrasena(CORREO, new CambiarContrasenaRequest(CLAVE, "debil")))
                .isInstanceOf(BusinessExceptions.BadRequestException.class);
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void eliminarCuentaSinHistorial() {
        when(usuarioRepository.findByCorreo(CORREO)).thenReturn(Optional.of(ana));
        when(trabajoRepository.contarPorUsuario(1L)).thenReturn(0L);
        when(solicitudRepository.contarPorUsuario(1L)).thenReturn(0L);

        useCase.eliminarCuenta(CORREO, CLAVE);

        verify(usuarioRepository).deleteById(1L);
    }

    @Test
    void eliminarCuentaConHistorialEsConflicto() {
        when(usuarioRepository.findByCorreo(CORREO)).thenReturn(Optional.of(ana));
        when(trabajoRepository.contarPorUsuario(1L)).thenReturn(2L);

        assertThatThrownBy(() -> useCase.eliminarCuenta(CORREO, CLAVE))
                .isInstanceOf(BusinessExceptions.ConflictException.class);
        verify(usuarioRepository, never()).deleteById(anyLong());
    }

    @Test
    void eliminarCuentaConContrasenaIncorrectaSeRechaza() {
        when(usuarioRepository.findByCorreo(CORREO)).thenReturn(Optional.of(ana));

        assertThatThrownBy(() -> useCase.eliminarCuenta(CORREO, "Equivocada.1"))
                .isInstanceOf(BusinessExceptions.BadRequestException.class);
        verify(usuarioRepository, never()).deleteById(anyLong());
    }

    @Test
    void unAdministradorNoPuedeEliminarSuPropiaCuenta() {
        Usuario admin = usuario(9L, "admin@jobsi.test", "3999999999", "ADMIN");
        when(usuarioRepository.findByCorreo("admin@jobsi.test")).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> useCase.eliminarCuenta("admin@jobsi.test", CLAVE))
                .isInstanceOf(BusinessExceptions.ConflictException.class);
        verify(usuarioRepository, never()).deleteById(anyLong());
    }

    private Usuario usuario(Long documento, String correo, String telefono, String rol) {
        return new Usuario(documento, "Ana", "Prueba", null, correo, passwordEncoder.encode(CLAVE), telefono,
                false, new Date(), 3, 4.5, new Genero(1L, "OTRO"), new Rol(UUID.randomUUID(), rol, null),
                List.of(), List.of());
    }
}
