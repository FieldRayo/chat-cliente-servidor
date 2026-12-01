package chat.servidor.chatamigos;

import chat.comun.modelo.Mensaje;
import chat.comun.modelo.Usuario;
import chat.comun.protocolo.Paquete;
import chat.servidor.bd.AmistadDAO;
import chat.servidor.bd.MensajeAmigoDAO;
import chat.servidor.bd.UsuarioDAO;
import chat.servidor.nucleo.ManejadorCliente;
import chat.servidor.nucleo.Servicio;
import chat.servidor.nucleo.Sesiones;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lógica de la Ventana 2: Chat de amigos (servidor).
 * Dueño: Integrante 10 · Ventana 2: Chat de amigos — Isaac Daniel Guzmán Chávez.
 *
 * <p>Atiende tres tipos de petición:
 * <ul>
 *   <li>{@code LISTA_AMIGOS}: contesta OK con un {@code ArrayList<Usuario>} con los amigos aceptados
 *       del remitente, cada uno marcado como conectado o no según {@link Sesiones}. Justo después
 *       entrega los mensajes que le llegaron mientras estaba desconectado.</li>
 *   <li>{@code HISTORIAL_AMIGO}: {@code Paquete(HISTORIAL_AMIGO, yo, amigo, null)}. Contesta OK con un
 *       {@code ArrayList<Mensaje>} con TODA la conversación guardada con ese amigo.</li>
 *   <li>{@code MSG_AMIGO}: {@code Paquete(MSG_AMIGO, de, para, texto)}. Se guarda SIEMPRE en la base de
 *       datos (este historial nunca se borra solo) y después se entrega: si el amigo está conectado le
 *       llega al momento, y si no, se queda pendiente hasta que inicie sesión. Al remitente se le
 *       contesta una sola vez: OK con {@code "entregado"} o {@code "pendiente"}, o ERROR si no se pudo
 *       guardar.</li>
 * </ul>
 *
 * <p><b>Diferencia con la Ventana 1</b> (08 · Usuarios): allí los mensajes son {@code MSG_TEMPORAL},
 * no se guardan en ningún lado y solo llegan a usuarios conectados. Aquí son {@code MSG_AMIGO}, se
 * guardan en la tabla {@code mensajes_amigos} y llegan aunque el amigo esté desconectado. Son dos
 * historiales distintos con la misma persona.
 *
 * <p>Se registra en {@code ServidorMain} para {@code MSG_AMIGO}, {@code HISTORIAL_AMIGO} y
 * {@code LISTA_AMIGOS}. Además, 09 · Amistades manda un {@code LISTA_AMIGOS} sin pedirlo a los dos
 * usuarios cuando se acepta o se elimina una amistad.
 */
public class ChatAmigosServicio implements Servicio {

    /** Largo máximo de un mensaje; el mismo tope que usa 08 · Usuarios. */
    public static final int MAX_LONGITUD = 1000;

    private final UsuarioDAO usuarios = new UsuarioDAO();
    private final AmistadDAO amistades = new AmistadDAO();
    private final MensajeAmigoDAO mensajes = new MensajeAmigoDAO();

    /**
     * Mensajes guardados que todavía no se le han podido entregar a alguien porque estaba
     * desconectado: nombre del destinatario -> paquetes en el orden en que se mandaron.
     * El texto nunca se pierde (está en la base de datos); esto solo sirve para que al conectarse
     * le aparezcan solos, sin tener que abrir el chat.
     */
    private final Map<String, List<Paquete>> pendientes = new ConcurrentHashMap<>();

    @Override
    public void atender(Paquete peticion, ManejadorCliente remitente) {
        switch (peticion.getTipo()) {
            case LISTA_AMIGOS -> responderLista(peticion, remitente);
            case HISTORIAL_AMIGO -> responderHistorial(peticion, remitente);
            case MSG_AMIGO -> recibirMensaje(peticion, remitente);
            default -> remitente.enviar(Paquete.error(peticion, "Petición no válida para el chat de amigos."));
        }
    }

    // ------------------------------------------------------------------ LISTA_AMIGOS

    /** Los amigos aceptados del remitente, cada uno marcado como conectado o no. */
    private void responderLista(Paquete peticion, ManejadorCliente remitente) {
        Usuario yo = usuarios.buscarPorNombre(peticion.getDe());
        if (yo == null) {
            remitente.enviar(Paquete.error(peticion, "No se encontró tu usuario."));
            return;
        }
        ArrayList<Usuario> lista = new ArrayList<>();
        Set<String> nombres = new HashSet<>();
        for (Usuario amigo : amistades.amigosDe(yo.getId())) {
            // Sin correo: no hace falta para la ventana y es un dato privado.
            Usuario publico = new Usuario(amigo.getId(), amigo.getNombreUsuario(), null, amigo.isBloqueado());
            publico.setConectado(Sesiones.estaConectado(amigo.getNombreUsuario()));
            lista.add(publico);
            nombres.add(amigo.getNombreUsuario());
        }
        remitente.enviar(Paquete.ok(peticion, lista));

        // La ventana 2 pide su lista al iniciar sesión: es el momento de soltarle lo pendiente.
        entregarPendientes(peticion.getDe(), nombres);
    }

    /**
     * Le entrega a {@code usuario} los mensajes que le llegaron mientras estaba desconectado.
     * Los de quien ya no es su amigo se descartan: esa conversación se borró con la amistad.
     */
    private void entregarPendientes(String usuario, Set<String> amigos) {
        List<Paquete> guardados = pendientes.remove(usuario);
        if (guardados == null) {
            return;
        }
        for (int i = 0; i < guardados.size(); i++) {
            Paquete mensaje = guardados.get(i);
            if (!amigos.contains(mensaje.getDe())) {
                continue;
            }
            if (!Sesiones.enviarA(usuario, mensaje)) {
                // Se desconectó otra vez a media entrega: lo que falta se vuelve a guardar.
                pendientes.computeIfAbsent(usuario, u -> new CopyOnWriteArrayList<>())
                        .addAll(guardados.subList(i, guardados.size()));
                return;
            }
        }
    }

    // ------------------------------------------------------------------ HISTORIAL_AMIGO

    /** Toda la conversación guardada con un amigo, de la más vieja a la más nueva. */
    private void responderHistorial(Paquete peticion, ManejadorCliente remitente) {
        Usuario yo = usuarios.buscarPorNombre(peticion.getDe());
        Usuario otro = usuarios.buscarPorNombre(peticion.getPara());
        if (yo == null || otro == null) {
            remitente.enviar(Paquete.error(peticion, "No se encontró ese usuario."));
            return;
        }
        if (!amistades.sonAmigos(yo.getId(), otro.getId())) {
            remitente.enviar(Paquete.error(peticion, "Ya no son amigos: no hay conversación que mostrar."));
            return;
        }
        remitente.enviar(Paquete.ok(peticion, new ArrayList<>(mensajes.historial(yo.getId(), otro.getId()))));
    }

    // ------------------------------------------------------------------ MSG_AMIGO

    /** Guarda el mensaje y lo entrega ahora o cuando el amigo se conecte. */
    private void recibirMensaje(Paquete peticion, ManejadorCliente remitente) {
        String para = peticion.getPara();
        if (para == null || para.isBlank()) {
            remitente.enviar(Paquete.error(peticion, "Elige a qué amigo escribirle."));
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

        Usuario yo = usuarios.buscarPorNombre(peticion.getDe());
        Usuario otro = usuarios.buscarPorNombre(para);
        if (yo == null || otro == null) {
            remitente.enviar(Paquete.error(peticion, "Ese usuario ya no existe."));
            return;
        }
        if (!amistades.sonAmigos(yo.getId(), otro.getId())) {
            remitente.enviar(Paquete.error(peticion, "Solo puedes escribirle a tus amigos."));
            return;
        }

        // Primero se guarda: aunque nadie lo reciba hoy, el historial de la ventana 2 no se pierde.
        if (!mensajes.guardar(yo.getId(), otro.getId(), texto)) {
            remitente.enviar(Paquete.error(peticion, "No se pudo guardar el mensaje."));
            return;
        }

        boolean entregado = Sesiones.enviarA(para, peticion);
        if (!entregado) {
            pendientes.computeIfAbsent(para, u -> new CopyOnWriteArrayList<>()).add(peticion);
        }
        // Una sola respuesta por mensaje, para que el cliente sepa cuál se entregó y cuál quedó esperando.
        remitente.enviar(Paquete.ok(peticion, entregado ? "entregado" : "pendiente"));
    }

    /** Para pruebas: cuántos mensajes están esperando a un usuario desconectado. */
    public int pendientesDe(String usuario) {
        List<Paquete> guardados = pendientes.get(usuario);
        return guardados == null ? 0 : guardados.size();
    }
}
