package chat.cliente.grupos;

import chat.cliente.amistades.Notificaciones;
import chat.cliente.app.Conexion;
import chat.comun.modelo.DetalleGrupo;
import chat.comun.modelo.Grupo;
import chat.comun.modelo.Usuario;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;
import chat.comun.ui.Tema;


import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ventana 3: mis grupos. Desde aquí se crea un grupo invitando a mis amigos, se abre su chat y se sale.
 * Las invitaciones llegan por el chat de amigos (10) y como notificación (09).
 *
 * <p>Contrato del menú ({@code VentanaPrincipal}): {@code new VentanaGrupos(conexion)}, se crea una vez al
 * iniciar sesión, oculta; por eso se suscribe en el constructor y recibe los mensajes aunque no esté abierta.
 * Cerrar esta ventana o un chat de grupo NO cierra la sesión ni te saca del grupo.
 */
public class VentanaGrupos extends JFrame {
    private static final int MINIMO_INVITADOS = 2;

    private final transient Conexion conexion;
    private final transient Grupos grupos;
    private final DefaultListModel<Grupo> modelo = new DefaultListModel<>();
    private final JList<Grupo> lista = new JList<>(modelo);
    private final JButton botonAbrir = new JButton("Abrir chat");
    private final JButton botonSalir = new JButton("Salir del grupo");
    /** Chats por id de grupo. Se cierran solos si el grupo desaparece de mi lista. */
    private final Map<Integer, ChatGrupo> chats = new HashMap<>();
    /** Mis amigos (de LISTA_AMIGOS): solo a ellos se les puede invitar. */
    private transient List<String> amigos = new ArrayList<>();

    public VentanaGrupos(Conexion conexion) {
        super("Grupos · " + conexion.getUsuario());
        this.conexion = conexion;
        this.grupos = new Grupos(conexion);

        construirInterfaz();
        suscribirse();
        grupos.pedirMisGrupos();
        conexion.enviar(new Paquete(Tipo.LISTA_AMIGOS, conexion.getUsuario(), null, null));
    }

    // ---------------------------------------------------------------- interfaz

    private void construirInterfaz() {
        Tema.lista(lista);
        lista.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        lista.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l, Object valor, int i,
                                                                    boolean sel, boolean foco) {
                super.getListCellRendererComponent(l, valor, i, sel, foco);
                Grupo g = (Grupo) valor;
                boolean mio = g.getNombreDueno().equals(conexion.getUsuario());
                setText(g.getNombre() + (mio ? "   (eres el dueño)" : "   (dueño: " + g.getNombreDueno() + ")"));
                setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
                return this;
            }
        });
        lista.addListSelectionListener(e -> actualizarBotones());
        lista.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) abrirSeleccionado();
            }
        });

        JButton botonCrear = new JButton("Crear grupo");
        Tema.primario(botonCrear);
        Tema.secundario(botonAbrir);
        Tema.peligro(botonSalir);
        botonCrear.addActionListener(e -> crearGrupo());
        botonAbrir.addActionListener(e -> abrirSeleccionado());
        botonSalir.addActionListener(e -> salirDelSeleccionado());
        JPanel botones = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 6));
        botones.add(botonCrear);
        botones.add(botonAbrir);
        botones.add(botonSalir);
        JLabel aviso = new JLabel("<html><center>Un grupo necesita al menos 3 integrantes contándote a ti.<br>"
                + "Si quedan menos, el grupo se elimina con su historial.</center></html>", JLabel.CENTER);
        aviso.setForeground(Tema.TEXTO_SECUNDARIO);
        aviso.setBorder(Tema.margen(0, 12, 12, 12));

        JScrollPane scroll = new JScrollPane(lista);
        scroll.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(10, 10, 4, 10),
                BorderFactory.createTitledBorder("Mis grupos")));
        JPanel sur = new JPanel(new BorderLayout());
        sur.add(botones, BorderLayout.NORTH);
        sur.add(aviso, BorderLayout.SOUTH);
        add(scroll, BorderLayout.CENTER);
        add(sur, BorderLayout.SOUTH);

        setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
        actualizarBotones();
        Tema.prepararVentana(this, 580, 560);
    }

    private void actualizarBotones() {
        boolean hay = lista.getSelectedValue() != null;
        botonAbrir.setEnabled(hay);
        botonSalir.setEnabled(hay);
    }

    // ---------------------------------------------------------------- red

    /** Los avisos llegan en el hilo de Swing, así que se puede tocar la ventana directamente. */
    private void suscribirse() {
        // OK con mi lista o con el detalle de un grupo, o la lista nueva que manda el servidor tras un cambio.
        conexion.alRecibir(Tipo.GRUPO_HISTORIAL, p -> {
            if (p.esError()) {
                mostrarError(p);
            } else if (p.getDatos() instanceof List<?> datos) {
                cargarLista(datos.stream().filter(Grupo.class::isInstance).map(Grupo.class::cast).toList());
            } else if (p.getDatos() instanceof DetalleGrupo detalle) {
                ChatGrupo chat = chats.get(detalle.getGrupo().getId());
                if (chat != null) chat.cargar(detalle);
            }
        });

        conexion.alRecibir(Tipo.GRUPO_MSG, p -> {
            if (p.esError()) {
                mostrarError(p);
            } else if (!p.esOk() && p.getDatos() instanceof String texto) {
                recibirMensaje(p.getPara(), p.getDe(), texto);
            }
        });

        conexion.alRecibir(Tipo.GRUPO_CREAR, p -> {
            if (p.esError()) {
                mostrarError(p);
            } else if (p.esOk() && p.getDatos() instanceof Grupo g) {
                abrirChat(g).mostrar();
            }
        });

        // OK/ERROR de lo que hace el dueño o de salir. GRUPO_INVITAR sin OK/ERROR es una invitación para mí:
        // esa la muestra el chat de amigos (10).
        for (Tipo tipo : List.of(Tipo.GRUPO_INVITAR, Tipo.GRUPO_QUITAR, Tipo.GRUPO_RENOMBRAR,
                Tipo.GRUPO_ELIMINAR, Tipo.GRUPO_SALIR, Tipo.GRUPO_RESPUESTA)) {
            conexion.alRecibir(tipo, p -> {
                if (p.esError()) {
                    mostrarError(p);
                } else if (p.esOk() && tipo != Tipo.GRUPO_RESPUESTA) {
                    JOptionPane.showMessageDialog(isShowing() ? this : null, String.valueOf(p.getDatos()),
                            "Grupos", JOptionPane.INFORMATION_MESSAGE);
                }
            });
        }

        // Mis amigos, para el formulario de crear grupo. Llega como OK o cuando 09 la manda tras un cambio.
        conexion.alRecibir(Tipo.LISTA_AMIGOS, p -> {
            if (!p.esError() && p.getDatos() instanceof List<?> datos) {
                amigos = datos.stream().filter(Usuario.class::isInstance).map(Usuario.class::cast)
                        .map(Usuario::getNombreUsuario).toList();
            }
        });
    }

    /** Reemplaza mi lista de grupos; cierra los chats de grupos donde ya no estoy y refresca los abiertos. */
    private void cargarLista(List<Grupo> nuevos) {
        Grupo elegido = lista.getSelectedValue();
        modelo.clear();
        nuevos.forEach(modelo::addElement);
        Set<Integer> ids = new HashSet<>();
        nuevos.forEach(g -> ids.add(g.getId()));
        chats.entrySet().removeIf(e -> {
            if (ids.contains(e.getKey())) return false;
            e.getValue().cerrarYBorrar(); // el grupo se eliminó o salí de él: su historial ya no está
            return true;
        });
        chats.forEach((id, chat) -> {
            if (grupos.estaMostrando(chat)) grupos.pedirDetalle(id);
        });
        if (elegido != null) {
            for (int i = 0; i < modelo.size(); i++) {
                if (modelo.get(i).getId() == elegido.getId()) lista.setSelectedIndex(i);
            }
        }
        actualizarBotones();
    }

    private void recibirMensaje(String idTexto, String de, String texto) {
        Grupo grupo = buscar(idTexto);
        if (grupo == null) return;
        ChatGrupo chat = abrirChat(grupo);
        boolean estabaOculto = !grupos.estaMostrando(chat);
        chat.mostrarRecibido(de, texto);
        if (estabaOculto) {
            Notificaciones.mostrar("Mensaje nuevo de " + de + " en el grupo «" + grupo.getNombre() + "».");
            conexion.avisar(this);
        }
    }

    private Grupo buscar(String idTexto) {
        for (int i = 0; i < modelo.size(); i++) {
            if (String.valueOf(modelo.get(i).getId()).equals(idTexto)) return modelo.get(i);
        }
        return null;
    }

    private void mostrarError(Paquete p) {
        JOptionPane.showMessageDialog(isShowing() ? this : null, String.valueOf(p.getDatos()),
                "Grupos", JOptionPane.WARNING_MESSAGE);
    }

    // ---------------------------------------------------------------- acciones

    private ChatGrupo abrirChat(Grupo grupo) {
        return chats.computeIfAbsent(grupo.getId(),
                id -> new ChatGrupo(grupos, id, grupo.getNombre(), conexion.getUsuario(), () -> amigos));
    }

    private void abrirSeleccionado() {
        Grupo grupo = lista.getSelectedValue();
        if (grupo != null) abrirChat(grupo).mostrar();
    }

    private void salirDelSeleccionado() {
        Grupo grupo = lista.getSelectedValue();
        if (grupo == null) return;
        String extra = grupo.getNombreDueno().equals(conexion.getUsuario())
                ? "\nEres el dueño: el grupo pasará al integrante más antiguo." : "";
        int r = JOptionPane.showConfirmDialog(this, "¿Salir del grupo «" + grupo.getNombre() + "»?"
                        + "\nSi quedan menos de 3 integrantes, el grupo se elimina con todo su historial." + extra,
                "Salir del grupo", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (r == JOptionPane.YES_OPTION) grupos.salir(grupo.getId());
    }

    /** Pide el nombre y al menos 2 amigos. El servidor vuelve a validar todo. */
    private void crearGrupo() {
        if (amigos.size() < MINIMO_INVITADOS) {
            JOptionPane.showMessageDialog(this, "Necesitas al menos " + MINIMO_INVITADOS
                    + " amigos para crear un grupo.\nAgrégalos desde la ventana Usuarios.", "Crear grupo",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        JTextField nombre = new JTextField(20);
        JPanel casillas = new JPanel();
        casillas.setLayout(new BoxLayout(casillas, BoxLayout.Y_AXIS));
        List<JCheckBox> opciones = new ArrayList<>();
        for (String amigo : amigos) {
            JCheckBox casilla = new JCheckBox(amigo);
            opciones.add(casilla);
            casillas.add(casilla);
        }
        JScrollPane scroll = new JScrollPane(casillas);
        scroll.setPreferredSize(new Dimension(260, 160));
        Object[] formulario = {"Nombre del grupo:", nombre, "Invita al menos a " + MINIMO_INVITADOS + " amigos:", scroll};

        while (true) {
            int r = JOptionPane.showConfirmDialog(this, formulario, "Crear grupo",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) return;
            List<String> elegidos = opciones.stream().filter(JCheckBox::isSelected).map(JCheckBox::getText).toList();
            if (nombre.getText().isBlank()) {
                JOptionPane.showMessageDialog(this, "Escribe el nombre del grupo.", "Crear grupo", JOptionPane.WARNING_MESSAGE);
            } else if (elegidos.size() < MINIMO_INVITADOS) {
                JOptionPane.showMessageDialog(this, "Elige al menos " + MINIMO_INVITADOS
                        + " amigos: el grupo necesita 3 integrantes contándote a ti.", "Crear grupo",
                        JOptionPane.WARNING_MESSAGE);
            } else {
                grupos.crear(nombre.getText().trim(), elegidos);
                return;
            }
        }
    }
}
