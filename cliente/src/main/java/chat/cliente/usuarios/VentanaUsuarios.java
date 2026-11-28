package chat.cliente.usuarios;

import chat.cliente.app.Conexion;
import chat.comun.modelo.Usuario;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;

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
import java.util.function.Consumer;

/**
 * Ventana 1: todos los usuarios registrados, separados en Conectados y Desconectados,
 * actualizada sola en tiempo real (sin botón de refrescar).
 *
 * <p>Cómo funciona:
 * <ol>
 *   <li>Al crearse (y cada vez que se muestra) pide {@code LISTA_USUARIOS} al servidor.</li>
 *   <li>Después se mantiene al día con {@code USUARIO_CONECTADO} y {@code USUARIO_DESCONECTADO}.</li>
 *   <li>Doble clic en un conectado (o el botón Chatear) abre un {@link ChatTemporal}.
 *       A los desconectados no se les puede escribir.</li>
 *   <li>Si alguien con quien hablas cierra sesión, su chat se cierra y su historial se borra.</li>
 * </ol>
 *
 * <p><b>Cerrar esta ventana NO cierra la sesión</b>: la X solo la oculta. Solo el botón
 * «Cerrar sesión» del menú principal manda LOGOUT.
 *
 * <p>Contrato del menú ({@code VentanaPrincipal}): {@code new VentanaUsuarios(conexion)}, se crea
 * una vez al iniciar sesión, oculta; por eso se suscribe en el constructor.
 */
public class VentanaUsuarios extends JFrame {
    private static final Color VERDE = new Color(0x1B7F3B);
    private static final Color GRIS = new Color(0x777777);

    private final transient Conexion conexion;
    private final transient DirectorioUsuarios directorio;
    /** Conversaciones abiertas, por nombre del otro usuario. Solo existen mientras el otro está conectado. */
    private final Map<String, ChatTemporal> chats = new HashMap<>();
    /**
     * A quién iban los MSG_TEMPORAL que aún no tienen respuesta, en orden de envío. El servidor contesta
     * cada uno con un OK o un ERROR en ese mismo orden, y el ERROR no dice a quién iba el mensaje.
     */
    private final ArrayDeque<String> enviosPendientes = new ArrayDeque<>();

    private final DefaultListModel<String> modeloConectados = new DefaultListModel<>();
    private final DefaultListModel<String> modeloDesconectados = new DefaultListModel<>();
    private final JList<String> listaConectados = new JList<>(modeloConectados);
    private final JList<String> listaDesconectados = new JList<>(modeloDesconectados);
    private final JPanel panelConectados = new JPanel(new BorderLayout());
    private final JPanel panelDesconectados = new JPanel(new BorderLayout());
    private final JButton botonChatear = new JButton("Chatear");
    private final JButton botonAgregarAmigo = new JButton("Agregar amigo");

    /**
     * Qué hace el botón «Agregar amigo». Recibe el nombre del usuario elegido.
     * Punto de integración con 09 · Amistades: cuando exista su clase {@code Amistades}, la línea
     * de abajo se cambia por {@code accionAgregarAmigo = new Amistades(conexion)::enviarSolicitud;}
     * (o se usa {@link #setAccionAgregarAmigo}). Aquí NO se implementa la lógica de amistades.
     */
    private transient Consumer<String> accionAgregarAmigo = this::amistadesNoDisponible;

    public VentanaUsuarios(Conexion conexion) {
        super("Usuarios · " + conexion.getUsuario());
        this.conexion = conexion;
        this.directorio = new DirectorioUsuarios(conexion.getUsuario());

        construirInterfaz();
        suscribirse();
        pedirLista();
    }

    /** Cambia lo que hace «Agregar amigo» (lo usa la integración con 09 · Amistades). */
    public void setAccionAgregarAmigo(Consumer<String> accion) {
        this.accionAgregarAmigo = accion;
    }

    // ---------------------------------------------------------------- interfaz

    private void construirInterfaz() {
        configurarLista(listaConectados, true);
        configurarLista(listaDesconectados, false);

        // Solo hay un usuario elegido a la vez, entre las dos listas.
        listaConectados.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && listaConectados.getSelectedIndex() >= 0) listaDesconectados.clearSelection();
            actualizarBotones();
        });
        listaDesconectados.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && listaDesconectados.getSelectedIndex() >= 0) listaConectados.clearSelection();
            actualizarBotones();
        });

        // Doble clic en un conectado abre el chat.
        listaConectados.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) chatearConSeleccionado();
            }
        });
        listaDesconectados.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && listaDesconectados.getSelectedValue() != null) {
                    JOptionPane.showMessageDialog(VentanaUsuarios.this,
                            "Solo puedes chatear con usuarios conectados.", "Usuarios", JOptionPane.INFORMATION_MESSAGE);
                }
            }
        });

        panelConectados.add(new JScrollPane(listaConectados), BorderLayout.CENTER);
        panelDesconectados.add(new JScrollPane(listaDesconectados), BorderLayout.CENTER);
        JPanel listas = new JPanel(new GridLayout(2, 1, 0, 8));
        listas.setBorder(BorderFactory.createEmptyBorder(10, 10, 4, 10));
        listas.add(panelConectados);
        listas.add(panelDesconectados);

        botonChatear.addActionListener(e -> chatearConSeleccionado());
        botonAgregarAmigo.addActionListener(e -> agregarAmigoSeleccionado());
        JPanel botones = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 4));
        botones.add(botonChatear);
        botones.add(botonAgregarAmigo);

        JLabel aviso = new JLabel("<html><center>Cerrar esta ventana no cierra tu sesión.<br>"
                + "Para salir usa «Cerrar sesión» en el menú principal.</center></html>", JLabel.CENTER);
        aviso.setForeground(Color.DARK_GRAY);
        aviso.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));

        JPanel sur = new JPanel(new BorderLayout());
        sur.add(botones, BorderLayout.NORTH);
        sur.add(aviso, BorderLayout.SOUTH);

        add(listas, BorderLayout.CENTER);
        add(sur, BorderLayout.SOUTH);

        // La X solo oculta: cerrar la ventana NO cierra la sesión.
        setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
        // Cada vez que se muestra se vuelve a pedir la lista (por si alguien se registró mientras tanto).
        addComponentListener(new ComponentAdapter() {
            @Override public void componentShown(ComponentEvent e) { pedirLista(); }
        });

        dibujarListas();
        setSize(320, 460);
        setLocationRelativeTo(null);
    }

    private void configurarLista(JList<String> lista, boolean conectados) {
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

    /** Vuelve a llenar las dos listas desde el directorio, conservando el usuario elegido. */
    private void dibujarListas() {
        String elegido = seleccionado();
        rellenar(modeloConectados, directorio.getConectados());
        rellenar(modeloDesconectados, directorio.getDesconectados());
        panelConectados.setBorder(BorderFactory.createTitledBorder("Conectados (" + modeloConectados.size() + ")"));
        panelDesconectados.setBorder(BorderFactory.createTitledBorder("Desconectados (" + modeloDesconectados.size() + ")"));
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
        botonChatear.setEnabled(listaConectados.getSelectedValue() != null);
        botonAgregarAmigo.setEnabled(seleccionado() != null);
    }

    /** El usuario elegido, esté en la lista que esté; null si no hay ninguno. */
    private String seleccionado() {
        String c = listaConectados.getSelectedValue();
        return c != null ? c : listaDesconectados.getSelectedValue();
    }

    // ---------------------------------------------------------------- red

    private void pedirLista() {
        conexion.enviar(new Paquete(Tipo.LISTA_USUARIOS, conexion.getUsuario(), null, null));
    }

    /** Los avisos llegan en el hilo de Swing, así que se puede tocar la ventana directamente. */
    private void suscribirse() {
        conexion.alRecibir(Tipo.LISTA_USUARIOS, p -> {
            if (p.esError()) {
                mostrarError(p);
            } else if (p.esOk() && p.getDatos() instanceof List<?> datos) {
                directorio.cargar(datos.stream().filter(Usuario.class::isInstance).map(Usuario.class::cast).toList());
                dibujarListas();
            }
        });
        conexion.alRecibir(Tipo.USUARIO_CONECTADO, p -> {
            directorio.marcarConectado((String) p.getDatos());
            dibujarListas();
        });
        conexion.alRecibir(Tipo.USUARIO_DESCONECTADO, p -> {
            String nombre = (String) p.getDatos();
            directorio.marcarDesconectado(nombre);
            ChatTemporal chat = chats.remove(nombre);
            if (chat != null) chat.cerrarYBorrar(); // cerró sesión: se pierde la conversación
            dibujarListas();
        });
        // Recibe los mensajes de otros y también el OK/ERROR con que el servidor contesta cada uno nuestro.
        conexion.alRecibir(Tipo.MSG_TEMPORAL, p -> {
            if (p.esOk()) {
                enviosPendientes.poll();
            } else if (p.esError()) {
                marcarNoEntregado(enviosPendientes.poll(), p);
            } else if (p.getDe() != null && p.getDatos() instanceof String texto) {
                ChatTemporal chat = abrirChat(p.getDe());
                chat.mostrarRecibido(texto);
                chat.avisarSinFoco();
            }
        });
    }

    /** El aviso va en el chat al que iba el mensaje; si ese chat ya se borró (el otro salió), no hay nada que avisar. */
    private void marcarNoEntregado(String para, Paquete error) {
        if (para == null) {
            mostrarError(error);
            return;
        }
        ChatTemporal chat = chats.get(para);
        if (chat != null) chat.marcarNoEntregado(String.valueOf(error.getDatos()));
    }

    private void mostrarError(Paquete p) {
        JOptionPane.showMessageDialog(isVisible() ? this : null, String.valueOf(p.getDatos()),
                "Usuarios", JOptionPane.WARNING_MESSAGE);
    }

    // ---------------------------------------------------------------- acciones

    /** La conversación con ese usuario: la que ya existe o una nueva (vacía). */
    private ChatTemporal abrirChat(String usuario) {
        return chats.computeIfAbsent(usuario, u -> new ChatTemporal(conexion, u, () -> enviosPendientes.add(u)));
    }

    private void chatearConSeleccionado() {
        String usuario = listaConectados.getSelectedValue();
        if (usuario != null && directorio.estaConectado(usuario)) {
            abrirChat(usuario).mostrar();
        }
    }

    private void agregarAmigoSeleccionado() {
        String usuario = seleccionado();
        if (usuario != null) accionAgregarAmigo.accept(usuario);
    }

    /** Acción por defecto mientras 09 · Amistades no esté integrado. */
    private void amistadesNoDisponible(String usuario) {
        JOptionPane.showMessageDialog(this,
                "La función de amistades todavía no está integrada.\nUsuario elegido: " + usuario,
                "Agregar amigo", JOptionPane.INFORMATION_MESSAGE);
    }
}
