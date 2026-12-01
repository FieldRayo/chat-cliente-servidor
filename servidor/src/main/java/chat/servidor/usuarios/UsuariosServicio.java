package chat.servidor.usuarios;

import chat.comun.modelo.Usuario;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;
import chat.servidor.bd.UsuarioDAO;
import chat.servidor.nucleo.ManejadorCliente;
import chat.servidor.nucleo.Servicio;
import chat.servidor.nucleo.Sesiones;

import java.util.ArrayList;

/**
 * Lógica de la Ventana 1: Usuarios (servidor).
 * Dueño: Integrante 08 · Ventana 1: Usuarios — Jorge.
 *
 * <p>Atiende dos tipos de petición:
 * <ul>
 *   <li>{@code LISTA_USUARIOS}: contesta OK con un {@code ArrayList<Usuario>} con TODOS los registrados.
 *       Cada uno trae {@code conectado} según {@link Sesiones}. No lleva el correo (no hace falta y es privado).</li>
 *   <li>{@code MSG_TEMPORAL}: {@code Paquete(MSG_TEMPORAL, de, para, texto)}. Se reenvía al destinatario
 *       con {@link Sesiones#enviarA} y al remitente se le contesta OK, o ERROR si no se pudo entregar:
 *       siempre una sola respuesta por mensaje, para que el cliente sepa cuál falló. Nada se guarda: ni
 *       en la BD ni en memoria. El {@code Despachador} ya deja en la bitácora quién le escribió a quién.</li>
 * </ul>
 *
 * <p>Los avisos {@code USUARIO_CONECTADO} / {@code USUARIO_DESCONECTADO} los difunde el núcleo
 * (03 · Servidor) al iniciar o cerrar sesión; aquí no se repiten.
 *
 * <p><b>Para activarlo</b>, 03 · Servidor agrega esta línea en {@code ServidorMain}, antes de arrancar:
 * <pre>
 * despachador.registrar(new UsuariosServicio(), Tipo.LISTA_USUARIOS, Tipo.MSG_TEMPORAL);
 * </pre>
 */
public class UsuariosServicio implements Servicio {

    /** Largo máximo de un mensaje, para que nadie sature a otro cliente. */
    public static final int MAX_LONGITUD = 1000;

    private static final UsuarioDAO USUARIOS = new UsuarioDAO();

    @Override
    public void atender(Paquete peticion, ManejadorCliente remitente) {
        switch (peticion.getTipo()) {
            case LISTA_USUARIOS -> responderLista(peticion, remitente);
            case MSG_TEMPORAL -> reenviarMensaje(peticion, remitente);
            default -> remitente.enviar(Paquete.error(peticion, "Petición no válida para usuarios."));
        }
    }

    private void responderLista(Paquete peticion, ManejadorCliente remitente) {
        remitente.enviar(Paquete.ok(peticion, listaPublica()));
    }

    /**
     * Manda a todos los conectados la lista de registrados actualizada (un {@code LISTA_USUARIOS} sin que lo
     * pidan). La usan 05 · Registro al crear una cuenta y 07 · Cuenta al eliminarla, para que la ventana 1
     * muestre siempre a todos los registrados.
     */
    public static void difundirLista() {
        ArrayList<Usuario> lista = listaPublica();
        for (String usuario : Sesiones.conectados()) {
            Sesiones.enviarA(usuario, new Paquete(Tipo.LISTA_USUARIOS, null, usuario, lista));
        }
    }

    /** Todos los registrados, cada uno marcado como conectado o no, sin correo. */
    private static ArrayList<Usuario> listaPublica() {
        ArrayList<Usuario> lista = new ArrayList<>();
        for (Usuario u : USUARIOS.listarTodos()) {
            Usuario publico = new Usuario(u.getId(), u.getNombreUsuario(), null, u.isBloqueado());
            publico.setConectado(Sesiones.estaConectado(u.getNombreUsuario()));
            lista.add(publico);
        }
        return lista;
    }

    /** Valida y entrega el mensaje. Solo se entrega a un usuario conectado. */
    private void reenviarMensaje(Paquete peticion, ManejadorCliente remitente) {
        String para = peticion.getPara();
        if (para == null || para.isBlank()) {
            remitente.enviar(Paquete.error(peticion, "Elige a quién escribirle."));
            return;
        }
        if (para.equals(peticion.getDe())) {
            remitente.enviar(Paquete.error(peticion, "No puedes escribirte a ti mismo."));
            return;
        }
        if (!(peticion.getDatos() instanceof String texto) || texto.isBlank()) {
            remitente.enviar(Paquete.error(peticion, "El mensaje está vacío."));
            return;
        }
        if (texto.length() > MAX_LONGITUD) {
            remitente.enviar(Paquete.error(peticion, "El mensaje es demasiado largo (máximo " + MAX_LONGITUD + ")."));
            return;
        }
        // El mensaje pasa por el servidor: el cliente nunca se conecta directo con otro cliente.
        if (Sesiones.enviarA(para, peticion)) {
            remitente.enviar(Paquete.ok(peticion, null));
        } else {
            remitente.enviar(Paquete.error(peticion, para + " ya no está conectado."));
        }
    }
}
