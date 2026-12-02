package chat.cliente.chatamigos;

import chat.cliente.amistades.Amistades;
import chat.cliente.amistades.Notificaciones;
import chat.cliente.app.Conexion;
import chat.cliente.grupos.Grupos;
import chat.comun.modelo.Grupo;
import chat.comun.modelo.Mensaje;
import chat.comun.modelo.Usuario;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;
import chat.comun.ui.Tema;


import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Ventana 2: mis amigos, separados en Conectados y Desconectados y actualizados en tiempo real.
 * Dueño: Integrante 10 · Ventana 2: Chat de amigos — Isaac Daniel Guzmán Chávez.
 *
 * <p><b>En qué se diferencia de la ventana 1</b> (08 · Usuarios):
 * <ol>
 *   <li>Solo aparecen los usuarios que aceptaron mi solicitud de amistad.</li>
 *   <li>Se puede escribir también a los <b>desconectados</b>: el mensaje se guarda y les llega
 *       cuando inicien sesión.</li>
 *   <li>La conversación <b>siempre</b> se conserva, y es distinta de la que se tenga con la misma
 *       persona en la ventana 1.</li>
 * </ol>
 *
 * <p>Cómo funciona:
 * <ol>
 *   <li>Al crearse (y cada vez que se muestra) pide {@code LISTA_AMIGOS} al servidor. Esa misma
 *       petición hace que el servidor entregue los mensajes que llegaron mientras no había sesión.</li>
 *   <li>Se mantiene al día con {@code USUARIO_CONECTADO} y {@code USUARIO_DESCONECTADO}.</li>
 *   <li>Doble clic en un amigo (o el botón Chatear) abre su {@link ChatAmigo}, que pide
 *       {@code HISTORIAL_AMIGO} y carga toda la conversación guardada.</li>
 * </ol>
 *
 * <p><b>Cerrar esta ventana NO cierra la sesión</b>: la X solo la oculta. Solo el botón
 * «Cerrar sesión» del menú principal manda LOGOUT.
 *
 * <p>Contrato del menú ({@code VentanaPrincipal}): {@code new VentanaAmigos(conexion)}, se crea una
 * vez al iniciar sesión, oculta; por eso se suscribe en el constructor y recibe los mensajes aunque
 * el usuario nunca la haya abierto.
 */
public class VentanaAmigos extends JFrame {
    private static final Color VERDE = Tema.EXITO;
    private static final Color GRIS = Tema.TEXTO_SECUNDARIO;

    private final transient Conexion conexion;
    private final transient DirectorioAmigos directorio;
    /** Conversaciones por nombre del amigo. A diferencia de la ventana 1, no se borran al desconectarse. */
    private final Map<String, ChatAmigo> chats = new HashMap<>();
    /**
     * A quién iban los MSG_AMIGO que aún no tienen respuesta, en orden de envío: el servidor contesta
     * cada uno con un OK o un ERROR en ese mismo orden y la respuesta no dice a quién iba.
     */
    private final ArrayDeque<String> enviosPendientes = new ArrayDeque<>();
    /** Lo mismo para los HISTORIAL_AMIGO que se pidieron y todavía no llegan. */
    private final ArrayDeque<String> historialesPendientes = new ArrayDeque<>();

    private final DefaultListModel<String> modeloConectados = new DefaultListModel<>();
    private final DefaultListModel<String> modeloDesconectados = new DefaultListModel<>();
    private final JList<String> listaConectados = new JList<>(modeloConectados);
    private final JList<String> listaDesconectados = new JList<>(modeloDesconectados);
    private final JPanel panelConectados = new JPanel(new BorderLayout());
    private final JPanel panelDesconectados = new JPanel(new BorderLayout());
    private final JButton botonChatear = new JButton("Chatear");
    private final JButton botonEliminarAmigo = new JButton("Eliminar amigo");

    /** Qué hace el botón «Eliminar amigo»: lo pide con {@link Amistades} (09 · Amistades). */
    private final transient Consumer<String> accionEliminarAmigo;

    /** Qué hacer al contestar una invitación a grupo que llegó por este chat: la manda 11 · Grupos. */
    private final transient BiConsumer<Paquete, Boolean> accionRespuestaGrupo;

    public VentanaAmigos(Conexion conexion) {
        super("Amigos · " + conexion.getUsuario());
        this.conexion = conexion;
        this.directorio = new DirectorioAmigos(conexion.getUsuario());
        this.accionEliminarAmigo = new Amistades(conexion)::eliminarAmigo;
        this.accionRespuestaGrupo = new Grupos(conexion)::responderInvitacion;

        construirInterfaz();
        suscribirse();
        pedirLista();
    }

    // ---------------------------------------------------------------- interfaz

    private void construirInterfaz() {
        configurarLista(listaConectados, true);
        configurarLista(listaDesconectados, false);

        // Solo hay un amigo elegido a la vez, entre las dos listas.
        listaConectados.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && listaConectados.getSelectedIndex() >= 0) listaDesconectados.clearSelection();
            actualizarBotones();
        });
        listaDesconectados.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && listaDesconectados.getSelectedIndex() >= 0) listaConectados.clearSelection();
            actualizarBotones();
        });

        // Doble clic abre el chat en CUALQUIERA de las dos listas: aquí sí se le escribe a los desconectados.
        MouseAdapter dobleClic = new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) chatearConSeleccionado();
            }
        };
        listaConectados.addMouseListener(dobleClic);
        listaDesconectados.addMouseListener(dobleClic);

        panelConectados.add(new JScrollPane(listaConectados), BorderLayout.CENTER);
        panelDesconectados.add(new JScrollPane(listaDesconectados), BorderLayout.CENTER);
        JPanel listas = new JPanel(new GridLayout(2, 1, 0, 8));
        listas.setBorder(BorderFactory.createEmptyBorder(10, 10, 4, 10));
        listas.add(panelConectados);
        listas.add(panelDesconectados);

        botonChatear.addActionListener(e -> chatearConSeleccionado());
        Tema.primario(botonChatear);
        Tema.peligro(botonEliminarAmigo);
        botonEliminarAmigo.addActionListener(e -> eliminarAmigoSeleccionado());
        JPanel botones = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 4));
        botones.add(botonChatear);
        botones.add(botonEliminarAmigo);

        JLabel aviso = new JLabel("<html><center>Puedes escribirle a un amigo aunque esté desconectado.<br>"
                + "La conversación queda guardada dentro de wasap 2.</center></html>", JLabel.CENTER);
        aviso.setForeground(Tema.TEXTO_SECUNDARIO);
        aviso.setBorder(Tema.margen(0, 12, 12, 12));

        JPanel sur = new JPanel(new BorderLayout());
        sur.add(botones, BorderLayout.NORTH);
        sur.add(aviso, BorderLayout.SOUTH);

        add(listas, BorderLayout.CENTER);
        add(sur, BorderLayout.SOUTH);

        // La X solo oculta: cerrar la ventana NO cierra la sesión.
        setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
        // Cada vez que se muestra se vuelve a pedir la lista (por si acabas de aceptar a alguien).
        addComponentListener(new ComponentAdapter() {
            @Override public void componentShown(ComponentEvent e) { pedirLista(); }
        });

        dibujarListas();
        Tema.prepararVentana(this, 480, 580);
    }

    private void configurarLista(JList<String> lista, boolean conectados) {
        Tema.lista(lista);
        lista.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        lista.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l, Object valor, int i,
                                                                    boolean sel, boolean foco) {
                JLabel etiqueta = (JLabel) super.getListCellRendererComponent(l, valor, i, sel, foco);
                etiqueta.setText((conectados ? "●  " : "○  ") + valor); // el símbolo, no solo el color
                if (!sel) etiqueta.setForeground(conectados ? VERDE : GRIS);
                return etiqueta;
            }
        });
    }

    /** Vuelve a llenar las dos listas desde el directorio, conservando el amigo elegido. */
    private void dibujarListas() {
        String elegido = seleccionado();
        rellenar(modeloConectados, directorio.getConectados());
        rellenar(modeloDesconectados, directorio.getDesconectados());
        panelConectados.setBorder(BorderFactory.createTitledBorder("Amigos conectados (" + modeloConectados.size() + ")"));
        panelDesconectados.setBorder(BorderFactory.createTitledBorder("Amigos desconectados (" + modeloDesconectados.size() + ")"));
        if (elegido != null) {
            listaConectados.setSelectedValue(elegido, true);
            listaDesconectados.setSelectedValue(elegido, true);
        }
        actualizarBotones();
        repaint();
    }

    private static void rellenar(DefaultListModel<String> modelo, List<String> nombres) {
        modelo.clear();
        nombres.forEach(modelo::addElement);
    }

    private void actualizarBotones() {
        boolean hayAmigo = seleccionado() != null;
        botonChatear.setEnabled(hayAmigo);          // conectado o no: a los dos se les puede escribir
        botonEliminarAmigo.setEnabled(hayAmigo);
    }

    /** El amigo elegido, esté en la lista que esté; null si no hay ninguno. */
    private String seleccionado() {
        String c = listaConectados.getSelectedValue();
        return c != null ? c : listaDesconectados.getSelectedValue();
    }

    // ---------------------------------------------------------------- red

    private void pedirLista() {
        conexion.enviar(new Paquete(Tipo.LISTA_AMIGOS, conexion.getUsuario(), null, null));
    }

    /** Los avisos llegan en el hilo de Swing, así que se puede tocar la ventana directamente. */
    private void suscribirse() {
        // La respuesta a nuestra petición (OK) o la lista que manda 09 · Amistades sin pedirla
        // cuando se acepta o se elimina una amistad.
        conexion.alRecibir(Tipo.LISTA_AMIGOS, p -> {
            if (p.esError()) {
                mostrarError(p);
            } else if (p.getDatos() instanceof List<?> datos) {
                directorio.cargar(datos.stream().filter(Usuario.class::isInstance).map(Usuario.class::cast).toList());
                olvidarExamigos();
                chats.values().forEach(ChatAmigo::actualizarEstado);
                dibujarListas();
            }
        });

        conexion.alRecibir(Tipo.USUARIO_CONECTADO, p -> cambioDeEstado((String) p.getDatos(), true));
        conexion.alRecibir(Tipo.USUARIO_DESCONECTADO, p -> cambioDeEstado((String) p.getDatos(), false));

        // Recibe los mensajes de los amigos y también el OK/ERROR con que el servidor contesta los nuestros.
        conexion.alRecibir(Tipo.MSG_AMIGO, p -> {
            if (p.esOk()) {
                confirmarEnvio(enviosPendientes.poll(), String.valueOf(p.getDatos()));
            } else if (p.esError()) {
                marcarNoEntregado(enviosPendientes.poll(), p);
            } else if (p.getDe() != null && p.getDatos() instanceof String texto) {
                ChatAmigo chat = abrirChat(p.getDe());
                chat.mostrarRecibido(texto);
                if (!conexion.estaMostrando(chat)) Notificaciones.mostrar("Mensaje nuevo de " + p.getDe() + ".");
                if (!conexion.estaMostrando(chat)) conexion.avisar(this);
            }
        });

        conexion.alRecibir(Tipo.HISTORIAL_AMIGO, p -> {
            String amigo = historialesPendientes.poll();
            if (p.esError()) {
                mostrarError(p);
            } else if (p.esOk() && amigo != null && p.getDatos() instanceof List<?> datos) {
                ChatAmigo chat = chats.get(amigo);
                if (chat != null) {
                    chat.cargarHistorial(datos.stream()
                            .filter(Mensaje.class::isInstance).map(Mensaje.class::cast).toList());
                }
            }
        });

        // 11 · Grupos manda la invitación por el chat de amigos (de = dueño, datos = Grupo); aquí se muestra.
        conexion.alRecibir(Tipo.GRUPO_INVITAR, p -> {
            if (p.esOk() || p.esError() || p.getDe() == null || !(p.getDatos() instanceof Grupo grupo)) return;
            ChatAmigo chat = abrirChat(p.getDe());
            chat.mostrarInvitacionGrupo(p.getDe() + " te invita al grupo «" + grupo.getNombre() + "»",
                    acepto -> accionRespuestaGrupo.accept(p, acepto));
        });
    }

    /** Un amigo se conectó o se desconectó: cambia de lista y su chat lo dice arriba. */
    private void cambioDeEstado(String nombre, boolean conectado) {
        if (nombre == null || !directorio.esAmigo(nombre)) return;
        if (conectado) {
            directorio.marcarConectado(nombre);
        } else {
            directorio.marcarDesconectado(nombre);
        }
        ChatAmigo chat = chats.get(nombre);
        if (chat != null) chat.actualizarEstado(); // el chat NO se borra: este historial se conserva
        dibujarListas();
    }

    /** El servidor guardó el mensaje: avisa en el chat si quedó esperando a que el amigo se conecte. */
    private void confirmarEnvio(String para, String resultado) {
        if (para == null) return;
        ChatAmigo chat = chats.get(para);
        if (chat != null && "pendiente".equals(resultado)) chat.marcarPendiente();
    }

    private void marcarNoEntregado(String para, Paquete error) {
        if (para == null) {
            mostrarError(error);
            return;
        }
        ChatAmigo chat = chats.get(para);
        if (chat != null) {
            chat.marcarNoEntregado(String.valueOf(error.getDatos()));
        } else {
            mostrarError(error);
        }
    }

    /**
     * Quien ya no está en la lista dejó de ser mi amigo (lo eliminé o me eliminó): su conversación
     * permanente se borró en el servidor, así que su chat se cierra y se olvida.
     */
    private void olvidarExamigos() {
        chats.entrySet().removeIf(e -> {
            if (directorio.esAmigo(e.getKey())) return false;
            e.getValue().cerrarYBorrar();
            return true;
        });
    }

    private void mostrarError(Paquete p) {
        JOptionPane.showMessageDialog(isVisible() ? this : null, String.valueOf(p.getDatos()),
                "Amigos", JOptionPane.WARNING_MESSAGE);
    }

    // ---------------------------------------------------------------- acciones

    /** La conversación con ese amigo: la que ya existe o una nueva, que pide su historial al servidor. */
    private ChatAmigo abrirChat(String amigo) {
        return chats.computeIfAbsent(amigo, a -> {
            ChatAmigo chat = new ChatAmigo(conexion, a,
                    () -> enviosPendientes.add(a), () -> directorio.estaConectado(a));
            historialesPendientes.add(a);
            conexion.enviar(new Paquete(Tipo.HISTORIAL_AMIGO, conexion.getUsuario(), a, null));
            return chat;
        });
    }

    private void chatearConSeleccionado() {
        String amigo = seleccionado();
        if (amigo != null) abrirChat(amigo).mostrar();
    }

    private void eliminarAmigoSeleccionado() {
        String amigo = seleccionado();
        if (amigo == null) return;
        int respuesta = JOptionPane.showConfirmDialog(this,
                "¿Eliminar a " + amigo + "?\nSe borrará para siempre la conversación que tienen aquí.",
                "Eliminar amigo", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (respuesta == JOptionPane.YES_OPTION) accionEliminarAmigo.accept(amigo);
    }
}
