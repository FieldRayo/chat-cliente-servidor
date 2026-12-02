package chat.cliente.app;

import chat.cliente.login.VentanaLogin;
import chat.comun.protocolo.Paquete;
import chat.comun.protocolo.Tipo;
import chat.comun.ui.Tema;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ComponentEvent;
import java.awt.event.ComponentListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.prefs.Preferences;

/** Contenedor de todas las vistas del cliente: la aplicación nunca abre una segunda ventana. */
public final class VentanaAplicacion extends JFrame implements Navegacion {
    private static final String CONEXION = "conexion";

    private final CardLayout tarjetas = new CardLayout();
    private final JPanel contenido = new JPanel(tarjetas);
    private final JButton volver = new JButton("← Volver");
    private final JLabel tituloVista = Tema.subtitulo("Conexión");
    private final Deque<JFrame> historial = new ArrayDeque<>();
    private final Map<JFrame, String> claves = new IdentityHashMap<>();
    private final Map<JFrame, Component> vistas = new IdentityHashMap<>();
    private final JPanel menu = new JPanel(new BorderLayout());
    private final Map<JFrame, JButton> botonesMenu = new IdentityHashMap<>();
    private final Map<JFrame, String> titulosMenu = new IdentityHashMap<>();
    private final java.util.Set<JFrame> pendientes = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private JFrame inicio;

    private Conexion conexion;
    private JFrame actual;
    private int consecutivo;

    public VentanaAplicacion() {
        super("wasap 2");
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(760, 620));
        setSize(1120, 760);
        setLocationRelativeTo(null);

        JPanel barra = new JPanel(new BorderLayout(16, 0));
        barra.setBackground(Tema.SUPERFICIE);
        barra.setBorder(Tema.margen(14, 22, 14, 22));
        Tema.secundario(volver);
        volver.addActionListener(e -> volver());
        volver.setVisible(false);
        barra.add(volver, BorderLayout.WEST);

        JPanel marca = new JPanel(new BorderLayout(12, 0));
        marca.setOpaque(false);
        JLabel nombre = Tema.titulo("wasap 2");
        nombre.setFont(nombre.getFont().deriveFont(20f));
        marca.add(nombre, BorderLayout.WEST);
        marca.add(tituloVista, BorderLayout.CENTER);
        barra.add(marca, BorderLayout.CENTER);

        contenido.setBackground(Tema.FONDO);
        menu.setBackground(Tema.SUPERFICIE);
        menu.setPreferredSize(new Dimension(232, 0));
        menu.setBorder(javax.swing.BorderFactory.createMatteBorder(0, 0, 0, 1, Tema.BORDE));
        menu.setVisible(false);
        setLayout(new BorderLayout());
        add(barra, BorderLayout.NORTH);
        add(menu, BorderLayout.WEST);
        add(contenido, BorderLayout.CENTER);
        mostrarConexion();

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                if (conexion != null && conexion.getUsuario() != null) {
                    conexion.enviar(new Paquete(Tipo.LOGOUT, conexion.getUsuario(), null, null));
                }
                dispose();
                System.exit(0);
            }
        });
    }

    private void mostrarConexion() {
        Preferences preferencias = Preferences.userNodeForPackage(ClienteMain.class);
        JTextField ip = new JTextField(preferencias.get("ip", "localhost"), 18);
        JTextField puerto = new JTextField(preferencias.get("puerto", String.valueOf(Paquete.PUERTO)), 8);
        JLabel estado = Tema.nota(" ");
        JButton conectar = new JButton("Conectar al servidor");
        Tema.campo(ip, "Dirección IP o localhost");
        Tema.campo(puerto, "Puerto del servidor");
        Tema.primario(conectar);

        JPanel formulario = Tema.tarjeta(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 6, 0);
        JLabel etiquetaIp = new JLabel("Dirección del servidor");
        etiquetaIp.setLabelFor(ip);
        formulario.add(etiquetaIp, c);
        c.gridy = 1;
        c.insets = new Insets(0, 0, 16, 0);
        formulario.add(ip, c);
        c.gridy = 2;
        c.insets = new Insets(0, 0, 6, 0);
        JLabel etiquetaPuerto = new JLabel("Puerto");
        etiquetaPuerto.setLabelFor(puerto);
        formulario.add(etiquetaPuerto, c);
        c.gridy = 3;
        c.insets = new Insets(0, 0, 18, 0);
        formulario.add(puerto, c);
        c.gridy = 4;
        c.insets = new Insets(0, 0, 10, 0);
        formulario.add(conectar, c);
        c.gridy = 5;
        c.insets = new Insets(0, 0, 0, 0);
        formulario.add(estado, c);

        JPanel cabecera = new JPanel(new BorderLayout(0, 6));
        cabecera.setOpaque(false);
        cabecera.add(Tema.titulo("Conecta wasap 2"), BorderLayout.NORTH);
        cabecera.add(Tema.subtitulo("Usa la dirección y el puerto que muestra el servidor."), BorderLayout.SOUTH);

        JPanel centro = new JPanel(new BorderLayout(0, 22));
        centro.setOpaque(false);
        centro.setBorder(Tema.margen(54, 0, 54, 0));
        centro.add(cabecera, BorderLayout.NORTH);
        centro.add(formulario, BorderLayout.CENTER);

        JPanel pagina = new JPanel(new GridBagLayout());
        pagina.setBackground(Tema.FONDO);
        pagina.add(centro);
        contenido.add(pagina, CONEXION);
        tarjetas.show(contenido, CONEXION);
        tituloVista.setText("Conexión");
        volver.setVisible(false);
        getRootPane().setDefaultButton(conectar);

        Runnable accion = () -> conectar(ip, puerto, estado, conectar, preferencias);
        conectar.addActionListener(e -> accion.run());
        puerto.addActionListener(e -> accion.run());
        SwingUtilities.invokeLater(ip::requestFocusInWindow);
    }

    private void conectar(JTextField ip, JTextField puerto, JLabel estado, JButton boton,
                          Preferences preferencias) {
        String direccion = ip.getText().trim();
        int numeroPuerto;
        try {
            numeroPuerto = Integer.parseInt(puerto.getText().trim());
            if (direccion.isEmpty() || numeroPuerto < 1 || numeroPuerto > 65_535) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException error) {
            estado.setForeground(Tema.PELIGRO);
            estado.setText("Escribe una dirección y un puerto entre 1 y 65535.");
            return;
        }

        boton.setEnabled(false);
        estado.setForeground(Tema.TEXTO_SECUNDARIO);
        estado.setText("Conectando…");
        Thread hilo = new Thread(() -> {
            try {
                Conexion nuevaConexion = new Conexion(direccion, numeroPuerto);
                SwingUtilities.invokeLater(() -> {
                    conexion = nuevaConexion;
                    conexion.setNavegacion(this);
                    preferencias.put("ip", direccion);
                    preferencias.put("puerto", String.valueOf(numeroPuerto));
                    mostrarRaiz(new VentanaLogin(conexion));
                });
            } catch (IOException | IllegalArgumentException error) {
                SwingUtilities.invokeLater(() -> {
                    boton.setEnabled(true);
                    estado.setForeground(Tema.PELIGRO);
                    estado.setText("No se pudo conectar. Revisa la dirección y enciende el servidor.");
                });
            }
        }, "wasap-2-conexion");
        hilo.setDaemon(true);
        hilo.start();
    }

    @Override
    public void mostrar(JFrame vista) {
        if (vista == actual) {
            activar(vista);
            return;
        }
        if (actual != null) {
            historial.remove(vista);
            historial.push(actual);
        }
        agregarYMostrar(vista);
    }

    @Override
    public void mostrarRaiz(JFrame vista) {
        limpiarVistas();
        historial.clear();
        configurarMenu(vista);
        agregarYMostrar(vista);
    }

    private void configurarMenu(JFrame vista) {
        menu.removeAll();
        botonesMenu.clear();
        titulosMenu.clear();
        pendientes.clear();
        inicio = null;
        if (!(vista instanceof ConMenu sesion)) {
            menu.setVisible(false);
            return;
        }
        inicio = vista;
        JPanel opciones = new JPanel(new java.awt.GridLayout(0, 1, 0, 4));
        opciones.setOpaque(false);
        opciones.setBorder(Tema.margen(18, 12, 12, 12));
        JLabel seccion = Tema.nota("NAVEGACIÓN");
        seccion.setBorder(Tema.margen(0, 10, 6, 0));
        opciones.add(seccion);
        opciones.add(botonMenu("Inicio", vista));
        for (Opcion opcion : sesion.opciones()) opciones.add(botonMenu(opcion.titulo(), opcion.vista()));

        JPanel pie = new JPanel(new BorderLayout(0, 10));
        pie.setOpaque(false);
        pie.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createMatteBorder(1, 0, 0, 0, Tema.BORDE), Tema.margen(14, 16, 16, 16)));
        JLabel usuario = new JLabel("● " + sesion.usuario());
        usuario.setForeground(Tema.EXITO);
        JButton salir = new JButton("Cerrar sesión");
        Tema.secundario(salir);
        salir.addActionListener(e -> sesion.cerrarSesion());
        pie.add(usuario, BorderLayout.NORTH);
        pie.add(salir, BorderLayout.SOUTH);

        menu.add(opciones, BorderLayout.NORTH);
        menu.add(pie, BorderLayout.SOUTH);
        menu.setVisible(true);
        menu.revalidate();
    }

    private JButton botonMenu(String titulo, JFrame destino) {
        JButton boton = new JButton(titulo);
        boton.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        boton.putClientProperty("JButton.buttonType", "borderless");
        boton.setBorder(Tema.margen(10, 14, 10, 14));
        boton.setFocusPainted(true);
        boton.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        boton.addActionListener(e -> {
            historial.clear();
            if (destino != inicio) historial.push(inicio);
            agregarYMostrar(destino);
        });
        botonesMenu.put(destino, boton);
        titulosMenu.put(destino, titulo);
        return boton;
    }

    private void marcarMenu() {
        botonesMenu.forEach((vista, boton) -> {
            boolean activo = vista == actual;
            boolean aviso = pendientes.contains(vista);
            boton.setText(titulosMenu.get(vista) + (aviso ? "   ●" : ""));
            boton.getAccessibleContext().setAccessibleName(titulosMenu.get(vista) + (aviso ? ", actividad nueva" : ""));
            boton.setOpaque(activo);
            boton.setContentAreaFilled(activo);
            boton.setBackground(activo ? Tema.PRIMARIO_SUAVE : Tema.SUPERFICIE);
            boton.setForeground(activo || aviso ? Tema.PRIMARIO : Tema.TEXTO_SECUNDARIO);
        });
    }

    @Override
    public void avisar(JFrame vista) {
        if (vista == actual || !botonesMenu.containsKey(vista)) return;
        pendientes.add(vista);
        marcarMenu();
    }

    private void agregarYMostrar(JFrame vista) {
        String clave = claves.computeIfAbsent(vista, ignorada -> "vista-" + consecutivo++);
        if (!vistas.containsKey(vista)) {
            Container panel = vista.getContentPane();
            Component componente = panel;
            if (esVistaCompacta(vista)) {
                panel.setPreferredSize(new Dimension(vista.getWidth(), vista.getHeight()));
                JPanel pagina = new JPanel(new GridBagLayout());
                pagina.setBackground(Tema.FONDO);
                pagina.add(panel);
                componente = pagina;
            }
            vistas.put(vista, componente);
            contenido.add(componente, clave);
        }
        actual = vista;
        tarjetas.show(contenido, clave);
        tituloVista.setText(vista.getTitle());
        volver.setVisible(!historial.isEmpty() && !botonesMenu.containsKey(vista));
        pendientes.remove(vista);
        marcarMenu();
        activar(vista);
    }

    private static boolean esVistaCompacta(JFrame vista) {
        String nombre = vista.getClass().getSimpleName();
        return nombre.equals("VentanaLogin")
                || nombre.equals("VentanaRegistro")
                || nombre.equals("VentanaRecuperar");
    }

    private void activar(JFrame vista) {
        JRootPane raizVista = vista.getRootPane();
        getRootPane().setDefaultButton(raizVista.getDefaultButton());
        ComponentEvent evento = new ComponentEvent(vista, ComponentEvent.COMPONENT_SHOWN);
        for (ComponentListener oyente : vista.getComponentListeners()) {
            oyente.componentShown(evento);
        }
        contenido.revalidate();
        contenido.repaint();
    }

    private void volver() {
        if (historial.isEmpty()) return;
        JFrame anterior = historial.pop();
        actual = anterior;
        tarjetas.show(contenido, claves.get(anterior));
        tituloVista.setText(anterior.getTitle());
        volver.setVisible(!historial.isEmpty() && !botonesMenu.containsKey(anterior));
        pendientes.remove(anterior);
        marcarMenu();
        activar(anterior);
    }

    @Override
    public boolean estaMostrando(JFrame vista) {
        return actual == vista;
    }

    @Override
    public void cerrar(JFrame vista) {
        Component panel = vistas.remove(vista);
        String clave = claves.remove(vista);
        historial.remove(vista);
        if (panel != null) contenido.remove(panel);
        boolean eraActual = actual == vista;
        vista.dispose();
        if (eraActual) {
            actual = null;
            if (!historial.isEmpty()) {
                JFrame anterior = historial.pop();
                agregarYMostrar(anterior);
            }
        }
        if (clave != null) contenido.revalidate();
    }

    @Override
    public void volverAlLogin() {
        if (conexion == null) return;
        conexion.setUsuario(null);
        conexion.quitarTodos();
        mostrarRaiz(new VentanaLogin(conexion));
    }

    private void limpiarVistas() {
        JFrame[] anteriores = vistas.keySet().toArray(JFrame[]::new);
        vistas.values().forEach(contenido::remove);
        vistas.clear();
        claves.clear();
        actual = null;
        for (JFrame vista : anteriores) vista.dispose();
    }
}
