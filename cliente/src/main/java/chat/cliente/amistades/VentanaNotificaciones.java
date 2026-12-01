package chat.cliente.amistades;

import chat.cliente.app.Conexion;
import chat.cliente.usuarios.VentanaUsuarios;
import chat.comun.modelo.Solicitud;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Lista de avisos: solicitudes de amistad (con Aceptar y Rechazar) y textos informativos.
 * Se crea una vez al iniciar sesión, oculta, y se muestra sola cuando llega algo nuevo.
 * Al crearse pide sus solicitudes pendientes y conecta el botón «Agregar amigo» de la ventana de usuarios.
 */
public class VentanaNotificaciones extends JFrame {
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private record Aviso(String texto, Solicitud solicitud, LocalTime hora) { }

    private final transient Amistades amistades;
    private final DefaultListModel<Aviso> modelo = new DefaultListModel<>();
    private final JList<Aviso> lista = new JList<>(modelo);
    private final JButton botonAceptar = new JButton("Aceptar");
    private final JButton botonRechazar = new JButton("Rechazar");
    private final JButton botonLimpiar = new JButton("Limpiar avisos");

    public VentanaNotificaciones(Conexion conexion) {
        super("Notificaciones · " + conexion.getUsuario());
        this.amistades = new Amistades(conexion);

        construirInterfaz();
        conexion.alRecibir(Tipo.NOTIFICACION, this::alNotificar);
        conexion.alRecibir(Tipo.SOLICITUD_AMISTAD, this::alResponder);
        conexion.alRecibir(Tipo.RESPUESTA_AMISTAD, this::alResponder);
        conexion.alRecibir(Tipo.ELIMINAR_AMIGO, this::alResponder);
        Notificaciones.registrar(this);

        amistades.pedirPendientes();
        // Después de que el menú termine de crear todas las ventanas, sin depender del orden.
        SwingUtilities.invokeLater(this::conectarAgregarAmigo);
    }

    private void construirInterfaz() {
        lista.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        lista.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l, Object valor, int i,
                                                                    boolean sel, boolean foco) {
                super.getListCellRendererComponent(l, valor, i, sel, foco);
                Aviso aviso = (Aviso) valor;
                setText(aviso.hora().format(HORA) + "   " + aviso.texto());
                setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
                return this;
            }
        });
        lista.addListSelectionListener(e -> actualizarBotones());

        botonAceptar.addActionListener(e -> responder(true));
        botonRechazar.addActionListener(e -> responder(false));
        botonLimpiar.addActionListener(e -> limpiar());
        actualizarBotones();

        JPanel botones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        botones.add(botonAceptar);
        botones.add(botonRechazar);
        botones.add(botonLimpiar);

        add(new JScrollPane(lista), BorderLayout.CENTER);
        add(botones, BorderLayout.SOUTH);
        setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
        setSize(440, 340);
        setLocationRelativeTo(null);
    }

    private void actualizarBotones() {
        Aviso elegido = lista.getSelectedValue();
        boolean esSolicitud = elegido != null && elegido.solicitud() != null;
        botonAceptar.setEnabled(esSolicitud);
        botonRechazar.setEnabled(esSolicitud);
    }

    private void responder(boolean aceptar) {
        Aviso elegido = lista.getSelectedValue();
        if (elegido == null || elegido.solicitud() == null) return;
        amistades.responderSolicitud(elegido.solicitud().getNombreSolicitante(), aceptar);
        modelo.removeElement(elegido);
    }

    private void limpiar() {
        for (int i = modelo.size() - 1; i >= 0; i--) {
            if (modelo.get(i).solicitud() == null) modelo.remove(i);
        }
    }

    private void alNotificar(Paquete p) {
        if (p.getDatos() instanceof Solicitud s) {
            agregarSolicitud(s);
        } else if (p.getDatos() instanceof String texto) {
            agregarTexto(texto);
        }
    }

    /** OK o ERROR de lo que hice yo: se anota, y los errores y el envío de solicitud se muestran al instante. */
    private void alResponder(Paquete p) {
        if (!p.esOk() && !p.esError()) return;
        String texto = String.valueOf(p.getDatos());
        modelo.addElement(new Aviso((p.esError() ? "Error: " : "") + texto, null, LocalTime.now()));
        if (p.esError()) {
            JOptionPane.showMessageDialog(isShowing() ? this : null, texto, "Amistades", JOptionPane.WARNING_MESSAGE);
        } else if (p.getRespuestaA() == Tipo.SOLICITUD_AMISTAD) {
            JOptionPane.showMessageDialog(isShowing() ? this : null, texto, "Amistades", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private void agregarSolicitud(Solicitud nueva) {
        for (int i = 0; i < modelo.size(); i++) {
            Solicitud existente = modelo.get(i).solicitud();
            if (existente != null && existente.getIdAmistad() == nueva.getIdAmistad()) return;
        }
        modelo.addElement(new Aviso(nueva.toString(), nueva, LocalTime.now()));
        llamarAtencion();
    }

    void agregarTexto(String texto) {
        modelo.addElement(new Aviso(texto, null, LocalTime.now()));
        llamarAtencion();
    }

    private void llamarAtencion() {
        if (!isVisible()) {
            setAutoRequestFocus(false);
            setVisible(true);
        }
        toFront();
    }

    private void conectarAgregarAmigo() {
        for (Frame f : Frame.getFrames()) {
            if (f instanceof VentanaUsuarios usuarios) {
                usuarios.setAccionAgregarAmigo(amistades::enviarSolicitud);
            }
        }
    }
}
