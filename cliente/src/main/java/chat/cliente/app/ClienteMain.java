package chat.cliente.app;

import chat.comun.ui.Tema;

import javax.swing.SwingUtilities;

/** Arranque de wasap 2: todas las vistas viven dentro de una sola ventana. */
public final class ClienteMain {
    private ClienteMain() { }

    public static void main(String[] args) {
        Tema.instalar();
        SwingUtilities.invokeLater(() -> new VentanaAplicacion().setVisible(true));
    }
}
