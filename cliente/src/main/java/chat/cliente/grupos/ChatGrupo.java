package chat.cliente.grupos;

import chat.comun.modelo.DetalleGrupo;
import chat.comun.modelo.Mensaje;
import chat.comun.ui.Tema;


import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Chat de UN grupo (ventana 3). Al abrirse pide {@code GRUPO_HISTORIAL} y carga todo lo que se ha dicho,
 * aunque el usuario se haya unido después. Los mensajes siempre se guardan en el servidor.
 * Si el usuario es el dueño, ve además los botones para administrar el grupo.
 */
class ChatGrupo extends JFrame {
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM HH:mm");
    /** El mismo tope que valida el servidor (GruposServicio.MAX_LONGITUD). */
    private static final int MAX_MENSAJE = 1000;

    private final transient Grupos grupos;
    private final int idGrupo;
    private final String yo;
    /** Mis amigos, para elegir a quién agregar. Los lleva {@link VentanaGrupos}. */
    private final transient Supplier<List<String>> amigos;

    private final JTextArea historial = new JTextArea();
    private final JTextField entrada = new JTextField();
    private final JLabel integrantes = new JLabel();
    private final JPanel panelDueno = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
    private transient DetalleGrupo actual;

    ChatGrupo(Grupos grupos, int idGrupo, String nombre, String yo, Supplier<List<String>> amigos) {
        super("Grupo · " + nombre);
        this.grupos = grupos;
        this.idGrupo = idGrupo;
        this.yo = yo;
        this.amigos = amigos;

        historial.setEditable(false);
        historial.setLineWrap(true);
        historial.setWrapStyleWord(true);
        historial.setMargin(new Insets(10, 12, 10, 12));
        historial.setBackground(Tema.SUPERFICIE);
        Tema.campo(entrada, "Escribe un mensaje para el grupo");
        integrantes.setBorder(Tema.margen(10, 12, 6, 12));

        JButton agregar = new JButton("Agregar amigo");
        JButton quitar = new JButton("Quitar integrante");
        JButton renombrar = new JButton("Renombrar");
        JButton eliminar = new JButton("Eliminar grupo");
        Tema.secundario(agregar);
        Tema.secundario(quitar);
        Tema.secundario(renombrar);
        Tema.peligro(eliminar);
        agregar.addActionListener(e -> agregarAmigo());
        quitar.addActionListener(e -> quitarIntegrante());
        renombrar.addActionListener(e -> renombrarGrupo());
        eliminar.addActionListener(e -> eliminarGrupo());
        panelDueno.add(new JLabel("Dueño:"));
        panelDueno.add(agregar);
        panelDueno.add(quitar);
        panelDueno.add(renombrar);
        panelDueno.add(eliminar);
        panelDueno.setVisible(false);

        JLabel aviso = new JLabel("Historial compartido · Los integrantes nuevos también pueden consultarlo");
        aviso.setForeground(Tema.TEXTO_SECUNDARIO);
        aviso.setBorder(Tema.margen(0, 12, 6, 12));

        JPanel norte = new JPanel(new BorderLayout());
        norte.add(integrantes, BorderLayout.NORTH);
        norte.add(aviso, BorderLayout.CENTER);
        norte.add(panelDueno, BorderLayout.SOUTH);

        JButton enviar = new JButton("Enviar");
        Tema.primario(enviar);
        enviar.addActionListener(e -> enviar());
        entrada.addActionListener(e -> enviar());
        JPanel abajo = new JPanel(new BorderLayout(8, 0));
        abajo.setBorder(Tema.margen(10, 12, 12, 12));
        abajo.add(entrada, BorderLayout.CENTER);
        abajo.add(enviar, BorderLayout.EAST);

        add(norte, BorderLayout.NORTH);
        add(new JScrollPane(historial), BorderLayout.CENTER);
        add(abajo, BorderLayout.SOUTH);
        setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE); // cerrar el chat no es salir del grupo
        Tema.prepararVentana(this, 720, 580);
        historial.setText("Cargando historial…\n");
    }

    /** Muestra la conversación dentro de la ventana única y pide el historial. */
    void mostrar() {
        grupos.pedirDetalle(idGrupo);
        grupos.mostrar(this);
        entrada.requestFocusInWindow();
    }

    void cerrarYBorrar() {
        historial.setText("");
        entrada.setText("");
        grupos.cerrar(this);
    }

    /** Respuesta a GRUPO_HISTORIAL: nombre, integrantes, botones del dueño y todo el historial. */
    void cargar(DetalleGrupo detalle) {
        actual = detalle;
        setTitle("Grupo · " + detalle.getGrupo().getNombre());
        String texto = "<html><b>" + detalle.getGrupo().getNombre() + "</b> · dueño: "
                + detalle.getGrupo().getNombreDueno() + "<br>Integrantes: " + String.join(", ", detalle.getMiembros());
        if (!detalle.getInvitados().isEmpty()) {
            texto += "<br>Invitados sin contestar: " + String.join(", ", detalle.getInvitados());
        }
        integrantes.setText(texto + "</html>");
        panelDueno.setVisible(yo.equals(detalle.getGrupo().getNombreDueno()));

        historial.setText("");
        if (detalle.getMensajes().isEmpty()) {
            historial.append("(Todavía no hay mensajes. Puedes escribir aunque los invitados no hayan aceptado.)\n");
        }
        for (Mensaje m : detalle.getMensajes()) {
            agregar(m.getFecha(), yo.equals(m.getNombreEmisor()) ? "Yo" : m.getNombreEmisor(), m.getContenido());
        }
        revalidate();
    }

    void mostrarRecibido(String de, String texto) {
        agregar(LocalDateTime.now(), de, texto);
    }

    void anotar(String texto) {
        historial.append("    " + texto + "\n");
        historial.setCaretPosition(historial.getDocument().getLength());
    }

    private void enviar() {
        String texto = entrada.getText().trim();
        if (texto.isEmpty()) return;
        if (texto.length() > MAX_MENSAJE) {
            JOptionPane.showMessageDialog(this, "El mensaje es demasiado largo (máximo " + MAX_MENSAJE
                    + " caracteres).", "Grupos", JOptionPane.WARNING_MESSAGE);
            return;
        }
        grupos.enviarMensaje(idGrupo, texto);
        agregar(LocalDateTime.now(), "Yo", texto);
        entrada.setText("");
    }

    private void agregar(LocalDateTime cuando, String quien, String texto) {
        historial.append("[" + cuando.format(FECHA_HORA) + "] " + quien + ": " + texto + "\n");
        historial.setCaretPosition(historial.getDocument().getLength());
    }

    // ---------------------------------------------------------------- opciones del dueño

    private void agregarAmigo() {
        List<String> candidatos = new ArrayList<>(amigos.get());
        if (actual != null) {
            candidatos.removeAll(actual.getMiembros());
            candidatos.removeAll(actual.getInvitados());
        }
        String elegido = elegir("¿A qué amigo quieres invitar?", candidatos,
                "Todos tus amigos ya están en el grupo o invitados.");
        if (elegido != null) grupos.invitar(idGrupo, elegido);
    }

    private void quitarIntegrante() {
        List<String> candidatos = new ArrayList<>();
        if (actual != null) {
            candidatos.addAll(actual.getMiembros());
            candidatos.addAll(actual.getInvitados());
        }
        candidatos.remove(yo);
        String elegido = elegir("¿A quién quieres quitar? Si quedan menos de 3, el grupo se elimina.",
                candidatos, "No hay a quién quitar.");
        if (elegido != null) grupos.quitar(idGrupo, elegido);
    }

    private void renombrarGrupo() {
        String nombre = (String) JOptionPane.showInputDialog(this, "Nuevo nombre del grupo:", "Renombrar",
                JOptionPane.PLAIN_MESSAGE, null, null, actual != null ? actual.getGrupo().getNombre() : "");
        if (nombre != null && !nombre.isBlank()) grupos.renombrar(idGrupo, nombre.trim());
    }

    private void eliminarGrupo() {
        int r = JOptionPane.showConfirmDialog(this,
                "¿Eliminar el grupo para todos? Se borrará todo su historial.", "Eliminar grupo",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (r == JOptionPane.YES_OPTION) grupos.eliminar(idGrupo);
    }

    private String elegir(String pregunta, List<String> opciones, String siNoHay) {
        if (opciones.isEmpty()) {
            JOptionPane.showMessageDialog(this, siNoHay, "Grupos", JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        JComboBox<String> combo = new JComboBox<>(opciones.toArray(String[]::new));
        int r = JOptionPane.showConfirmDialog(this, new Object[] {pregunta, combo}, "Grupos",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        return r == JOptionPane.OK_OPTION ? (String) combo.getSelectedItem() : null;
    }
}
