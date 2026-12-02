package chat.cliente.grupos;

import chat.cliente.app.Conexion;
import chat.comun.modelo.DetalleGrupo;
import chat.comun.modelo.Grupo;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;


import javax.swing.JFrame;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Peticiones de grupos hacia el servidor. Las respuestas las recibe {@link VentanaGrupos}.
 * El protocolo completo está en {@code GruposServicio} (servidor).
 */
public class Grupos {
    private final Conexion conexion;

    public Grupos(Conexion conexion) {
        this.conexion = conexion;
    }

    /** La contesta 10 · Chat de amigos con los botones de la invitación que llegó por el chat. */
    public void responderInvitacion(Paquete invitacion, boolean aceptar) {
        if (invitacion.getDatos() instanceof Grupo grupo) {
            enviar(Tipo.GRUPO_RESPUESTA, grupo.getId(), aceptar);
        }
    }

    void pedirMisGrupos() {
        conexion.enviar(new Paquete(Tipo.GRUPO_HISTORIAL, conexion.getUsuario(), null, null));
    }

    void pedirDetalle(int idGrupo) {
        enviar(Tipo.GRUPO_HISTORIAL, idGrupo, null);
    }

    void crear(String nombre, List<String> invitados) {
        conexion.enviar(new Paquete(Tipo.GRUPO_CREAR, conexion.getUsuario(), null,
                DetalleGrupo.paraCrear(nombre, new ArrayList<>(invitados))));
    }

    void enviarMensaje(int idGrupo, String texto) {
        enviar(Tipo.GRUPO_MSG, idGrupo, texto);
    }

    void invitar(int idGrupo, String amigo) {
        enviar(Tipo.GRUPO_INVITAR, idGrupo, amigo);
    }

    void quitar(int idGrupo, String integrante) {
        enviar(Tipo.GRUPO_QUITAR, idGrupo, integrante);
    }

    void renombrar(int idGrupo, String nombre) {
        enviar(Tipo.GRUPO_RENOMBRAR, idGrupo, nombre);
    }

    void eliminar(int idGrupo) {
        enviar(Tipo.GRUPO_ELIMINAR, idGrupo, null);
    }

    void salir(int idGrupo) {
        enviar(Tipo.GRUPO_SALIR, idGrupo, null);
    }

    void mostrar(JFrame vista) {
        conexion.mostrar(vista);
    }

    boolean estaMostrando(JFrame vista) {
        return conexion.estaMostrando(vista);
    }

    void cerrar(JFrame vista) {
        conexion.cerrar(vista);
    }

    private void enviar(Tipo tipo, int idGrupo, Serializable datos) {
        conexion.enviar(new Paquete(tipo, conexion.getUsuario(), String.valueOf(idGrupo), datos));
    }
}
