package chat.cliente.amistades;

import chat.cliente.app.Conexion;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;

/** Peticiones de amistad hacia el servidor. Las respuestas las muestra {@link VentanaNotificaciones}. */
public class Amistades {
    private final transient Conexion conexion;

    public Amistades(Conexion conexion) {
        this.conexion = conexion;
    }

    public void enviarSolicitud(String usuario) {
        conexion.enviar(new Paquete(Tipo.SOLICITUD_AMISTAD, conexion.getUsuario(), usuario, null));
    }

    public void responderSolicitud(String solicitante, boolean aceptar) {
        conexion.enviar(new Paquete(Tipo.RESPUESTA_AMISTAD, conexion.getUsuario(), solicitante, aceptar));
    }

    public void eliminarAmigo(String amigo) {
        conexion.enviar(new Paquete(Tipo.ELIMINAR_AMIGO, conexion.getUsuario(), amigo, null));
    }

    void pedirPendientes() {
        conexion.enviar(new Paquete(Tipo.SOLICITUD_AMISTAD, conexion.getUsuario(), null, null));
    }
}
