package chat.comun.ui;

import com.formdev.flatlaf.FlatDarkLaf;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.plaf.FontUIResource;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.awt.LayoutManager;

/** Sistema visual compartido por las aplicaciones de cliente y servidor. */
public final class Tema {
    public static final Color FONDO = new Color(0x0B1117);
    public static final Color SUPERFICIE = new Color(0x131C24);
    public static final Color TEXTO = new Color(0xF2F5F7);
    public static final Color TEXTO_SECUNDARIO = new Color(0xA5B2BE);
    public static final Color PRIMARIO = new Color(0x2DD4A8);
    public static final Color PRIMARIO_SUAVE = new Color(0x163B35);
    public static final Color EXITO = new Color(0x4ADE80);
    public static final Color ADVERTENCIA = new Color(0xFBBF24);
    public static final Color PELIGRO = new Color(0xFB7185);
    public static final Color BORDE = new Color(0x263542);

    private static final int ALTO_CONTROL = 42;
    private static final int RADIO = 12;
    private static final int RADIO_TARJETA = 16;
    private static boolean instalado;

    private Tema() { }

    /** Instala el look and feel antes de crear cualquier componente Swing. */
    public static synchronized void instalar() {
        if (instalado) {
            return;
        }
        FlatDarkLaf.setup();
        UIManager.put("defaultFont", new FontUIResource("SansSerif", Font.PLAIN, 14));
        UIManager.put("Component.arc", RADIO);
        UIManager.put("Button.arc", RADIO);
        UIManager.put("TextComponent.arc", RADIO);
        UIManager.put("CheckBox.arc", 6);
        UIManager.put("ProgressBar.arc", RADIO);
        UIManager.put("Component.focusWidth", 2);
        UIManager.put("Component.innerFocusWidth", 1);
        UIManager.put("Component.minimumHeight", ALTO_CONTROL);
        UIManager.put("Button.minimumHeight", ALTO_CONTROL);
        UIManager.put("Button.minimumWidth", 96);
        UIManager.put("ScrollBar.width", 12);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
        UIManager.put("Table.rowHeight", 36);
        UIManager.put("List.rowHeight", 38);
        UIManager.put("Panel.background", FONDO);
        UIManager.put("TextField.background", SUPERFICIE);
        UIManager.put("PasswordField.background", SUPERFICIE);
        UIManager.put("TextArea.background", SUPERFICIE);
        UIManager.put("ComboBox.background", SUPERFICIE);
        UIManager.put("Table.background", SUPERFICIE);
        UIManager.put("List.background", SUPERFICIE);
        UIManager.put("ScrollPane.border", new com.formdev.flatlaf.ui.FlatLineBorder(
                new Insets(1, 1, 1, 1), BORDE, 1f, RADIO));
        UIManager.put("TitledBorder.border", BorderFactory.createEmptyBorder(4, 0, 0, 0));
        UIManager.put("TitledBorder.titleColor", TEXTO_SECUNDARIO);
        UIManager.put("TitledBorder.font", new FontUIResource("SansSerif", Font.BOLD, 13));
        UIManager.put("TabbedPane.selectedBackground", SUPERFICIE);
        UIManager.put("TabbedPane.underlineColor", PRIMARIO);
        UIManager.put("TableHeader.background", SUPERFICIE);
        UIManager.put("ProgressBar.foreground", PRIMARIO);
        instalado = true;
    }

    public static void prepararVentana(JFrame ventana, int ancho, int alto) {
        ventana.getContentPane().setBackground(FONDO);
        ventana.setSize(ancho, alto);
        ventana.setMinimumSize(new Dimension(Math.min(ancho, 360), Math.min(alto, 280)));
        ventana.setLocationRelativeTo(null);
    }

    public static JPanel tarjeta(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(true);
        panel.setBackground(SUPERFICIE);
        panel.putClientProperty("FlatLaf.style", "arc:" + RADIO_TARJETA);
        panel.setBorder(new com.formdev.flatlaf.ui.FlatLineBorder(
                new Insets(22, 22, 22, 22), BORDE, 1f, RADIO_TARJETA));
        return panel;
    }

    public static Border margen(int superior, int izquierda, int inferior, int derecha) {
        return BorderFactory.createEmptyBorder(superior, izquierda, inferior, derecha);
    }

    public static JLabel titulo(String texto) {
        JLabel etiqueta = new JLabel(texto);
        etiqueta.setForeground(TEXTO);
        etiqueta.setFont(etiqueta.getFont().deriveFont(Font.BOLD, 24f));
        return etiqueta;
    }

    public static JLabel subtitulo(String texto) {
        JLabel etiqueta = new JLabel(texto);
        etiqueta.setForeground(TEXTO_SECUNDARIO);
        etiqueta.setFont(etiqueta.getFont().deriveFont(Font.PLAIN, 14f));
        return etiqueta;
    }

    public static JLabel nota(String texto) {
        JLabel etiqueta = subtitulo(texto);
        etiqueta.setHorizontalAlignment(SwingConstants.LEFT);
        return etiqueta;
    }

    public static void campo(JTextField campo, String descripcion) {
        campo.putClientProperty("JTextField.placeholderText", descripcion);
        campo.getAccessibleContext().setAccessibleDescription(descripcion);
        campo.setMinimumSize(new Dimension(120, ALTO_CONTROL));
    }

    public static void primario(AbstractButton boton) {
        boton.setBackground(PRIMARIO);
        boton.setForeground(new Color(0x06110E));
        prepararBoton(boton);
    }

    public static void secundario(AbstractButton boton) {
        boton.setBackground(PRIMARIO_SUAVE);
        boton.setForeground(PRIMARIO);
        prepararBoton(boton);
    }

    public static void peligro(AbstractButton boton) {
        boton.setBackground(PELIGRO);
        boton.setForeground(Color.WHITE);
        prepararBoton(boton);
    }

    /** Tarjeta de acceso del inicio: insignia con inicial, título y descripción; resalta al pasar el cursor. */
    public static JButton tarjetaAcceso(String inicial, String titulo, String descripcion) {
        JButton boton = new JButton("<html><table cellpadding='0' cellspacing='0'><tr>"
                + "<td valign='top'><div style='background:#163b35;color:#2dd4a8;font-weight:bold;"
                + "font-size:15px;padding:6px 10px'>" + inicial + "</div></td>"
                + "<td width='14'></td><td><b style='font-size:15px;color:#f2f5f7'>" + titulo
                + "</b><br><span style='color:#a5b2be'>" + descripcion + "</span></td></tr></table></html>");
        boton.setHorizontalAlignment(SwingConstants.LEFT);
        boton.setVerticalAlignment(SwingConstants.CENTER);
        boton.setPreferredSize(new Dimension(300, 104));
        boton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        boton.getAccessibleContext().setAccessibleName(titulo);
        boton.getAccessibleContext().setAccessibleDescription(descripcion);
        boton.putClientProperty("FlatLaf.style", "arc:" + RADIO_TARJETA
                + ";margin:18,20,18,20;background:#131c24;hoverBackground:#182630;pressedBackground:#1c2d38"
                + ";borderColor:#263542;hoverBorderColor:#2dd4a8;focusedBorderColor:#2dd4a8;borderWidth:1");
        return boton;
    }

    private static void prepararBoton(AbstractButton boton) {
        boton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        boton.setFocusPainted(true);
        boton.putClientProperty("JButton.buttonType", "roundRect");
    }

    public static void lista(JList<?> lista) {
        lista.setFixedCellHeight(38);
        lista.setSelectionBackground(PRIMARIO_SUAVE);
        lista.setSelectionForeground(TEXTO);
        lista.setBorder(margen(4, 4, 4, 4));
    }

    public static void tabla(JTable tabla) {
        tabla.setRowHeight(36);
        tabla.setShowVerticalLines(false);
        tabla.setGridColor(BORDE);
        tabla.setSelectionBackground(PRIMARIO_SUAVE);
        tabla.setSelectionForeground(TEXTO);
        tabla.getTableHeader().setReorderingAllowed(false);
    }
}
