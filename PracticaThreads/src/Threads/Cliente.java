package Threads;

import javax.swing.*;

import java.io.*;
import javax.swing.border.*;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.*;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** — Chat Cliente — Interfaz Swing**/

public class Cliente extends JFrame {

    // Conexión
    private static final String HOST = "localhost";
    private static final int PUERTO = 5005;

    private Socket socket;
    private BufferedReader entrada;
    private PrintWriter salida;
    private volatile boolean conectado = false;

    // UI
    private JTextPane areaMensajes;
    private StyledDocument docMensajes;
    private JTextField campoEntrada;
    private JLabel labelEstado;
    private JLabel labelNombre;
    private JButton btnEnviar;
    private JButton btnSalir;

    // Historial de comandos
    private final java.util.Deque<String> historialCmds = new java.util.ArrayDeque<>();
    private java.util.List<String> historialLista = new java.util.ArrayList<>();
    private int historialIdx = -1;

    // Nombre del usuario
    private String miNombre = "";

    // Estilos de texto
    private Style estiloNormal, estiloPrivado, estiloServidor, estiloPropio, estiloError, estiloSistema;

    // Colores y fuentes
    private static final Color C_BG = new Color(18, 20, 28);
    private static final Color C_INPUT_BG = new Color(30, 33, 45);
    private static final Color C_PANEL = new Color(24, 27, 38);
    private static final Color C_ACCENT = new Color(99, 179, 237);
    private static final Color C_GREEN = new Color(72, 199, 142);
    private static final Color C_RED = new Color(252, 110, 110);
    private static final Color C_YELLOW = new Color(250, 210, 100);
    private static final Color C_PURPLE = new Color(180, 130, 255);
    private static final Color C_GRAY = new Color(120, 130, 155);
    private static final Color C_WHITE = new Color(220, 225, 240);
    private static final Color C_BORDER = new Color(50, 55, 75);
    private static final Font F_MONO = new Font("Consolas", Font.PLAIN, 13);
    private static final Font F_UI = new Font("Segoe UI", Font.PLAIN, 13);
    private static final Font F_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    private static final DateTimeFormatter TIMEFMT = DateTimeFormatter.ofPattern("HH:mm");

    // ---------------------------------------------------------


    public Cliente() {
        super("Chat -- desconectado");
        iniciarUI();
        mostrarDialogoConexion();
    }

    // Construcción UI
    private void iniciarUI() {
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                cerrar();
            }
        });

        getContentPane().setBackground(C_BG);
        setLayout(new BorderLayout(0, 0));

        add(crearHeader(), BorderLayout.NORTH);
        add(crearAreaChat(), BorderLayout.CENTER);
        add(crearPanelInferior(), BorderLayout.SOUTH);

        setSize(780, 580);
        setMinimumSize(new Dimension(600, 420));
        setLocationRelativeTo(null);
    }

    // Header
    private JPanel crearHeader() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(C_PANEL);
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, C_BORDER), BorderFactory.createEmptyBorder(10, 16, 10, 16)));

        JLabel titulo = new JLabel("CHAT CLIENTE");
        titulo.setFont(new Font("Consolas", Font.BOLD, 15));
        titulo.setForeground(C_ACCENT);

        JPanel derecha = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        derecha.setBackground(C_PANEL);

        labelNombre = new JLabel("-");
        labelNombre.setFont(F_BOLD);
        labelNombre.setForeground(C_YELLOW);

        labelEstado = new JLabel("● desconectado");
        labelEstado.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        labelEstado.setForeground(C_RED);

        derecha.add(labelNombre);
        derecha.add(labelEstado);
        return panel;
    }

    // Area de mensajes
    private JScrollPane crearAreaChat() {
        areaMensajes = new JTextPane();
        areaMensajes.setEditable(false);
        areaMensajes.setBackground(C_BG);
        areaMensajes.setFont(F_MONO);
        areaMensajes.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        docMensajes = areaMensajes.getStyledDocument();

        definirEstilos();

        JScrollPane scroll = new JScrollPane(areaMensajes);
        scroll.setBorder((BorderFactory.createEmptyBorder()));
        scroll.getVerticalScrollBar().setBackground(C_BG);
        scroll.setBackground(C_BG);
        return scroll;
    }

    private void definirEstilos() {
        Style base = StyleContext.getDefaultStyleContext().getStyle(StyleContext.DEFAULT_STYLE);

        estiloNormal = doc(base, "normal", C_WHITE, false);
        estiloPrivado = doc(base, "privado", C_PURPLE, true);
        estiloServidor = doc(base, "servidor", C_ACCENT, false);
        estiloPropio = doc(base, "propio", C_GREEN, false);
        estiloError = doc(base, "error", C_RED, false);
        estiloSistema = doc(base, "sistema", C_YELLOW, true);
    }

    private Style doc(Style base, String name, Color c, boolean bold) {
        Style s = areaMensajes.addStyle(name, base);
        StyleConstants.setForeground(s, c);
        StyleConstants.setBold(s, bold);
        StyleConstants.setFontFamily(s, "Consolas");
        StyleConstants.setFontSize(s, 13);
        return s;
    }

    // Panel inferior: comandos rápidos + campo de texto
    private JPanel crearPanelInferior() {
        JPanel panel = new JPanel(new BorderLayout(0, 0));
        panel.setBackground(C_PANEL);
        panel.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, C_BORDER));

        panel.add(crearBarraComandos(), BorderLayout.NORTH);
        panel.add(crearBarraEntrada(), BorderLayout.CENTER);

        return panel;
    }

    private JPanel crearBarraComandos() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        p.setBackground(C_PANEL);

        String[][] cmds = {
                {"ALL", "Mensaje a todos"},
                {"LIST", "Ver usuarios"},
                {"TIME", "Hora servidor"},
                {"HISTORY", "Historial"},
                {"AWAY", "Marcar ausente"},
                {"BACK", "Volver"},
                {"HELP", "Ayuda"}
        };

        for (String[] c : cmds) {
            JButton btn = crearBotonCmd(c[0], c[1]);
            p.add(btn);
        }
        return p;
    }

    private JButton crearBotonCmd(String cmd, String tooltip) {
        JButton btn = new JButton(cmd);
        btn.setFont(new Font("Consolas", Font.PLAIN, 11));
        btn.setBackground(C_INPUT_BG);
        btn.setForeground(C_ACCENT);
        btn.setFocusPainted(false);
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(C_BORDER, 1),
                BorderFactory.createEmptyBorder(3, 10, 3, 10)));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setToolTipText(tooltip);
        btn.addActionListener(e -> ejecutarCmdRapido(cmd));

        //Hover
        btn.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                btn.setBackground(new Color(50, 55, 75));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                btn.setBackground(C_INPUT_BG);
            }
        });
        return btn;
    }

    private JPanel crearBarraEntrada() {
        JPanel panel = new JPanel(new BorderLayout(8, 0));
        panel.setBackground(C_PANEL);
        panel.setBorder(BorderFactory.createEmptyBorder(6, 10, 10, 10));

        campoEntrada = new JTextField();
        campoEntrada.setFont(F_MONO);
        campoEntrada.setBackground(C_INPUT_BG);
        campoEntrada.setForeground(C_WHITE);
        campoEntrada.setCaretColor(C_ACCENT);
        campoEntrada.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(C_BORDER, 1),
                BorderFactory.createEmptyBorder(7, 10, 7, 10)));
        campoEntrada.setEnabled(false);

        // ENTER envía
        campoEntrada.addActionListener(e -> enviarMensaje());

        // Historial con ↑ / ↓
        campoEntrada.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_UP) {
                    navegarHistorial(-1);
                } else if (e.getKeyCode() == KeyEvent.VK_DOWN) {
                    navegarHistorial(1);
                }
            }
        });

        btnEnviar = crearBotonAccion("Enviar", C_ACCENT, new Color(30, 33, 45));
        btnEnviar.addActionListener(e -> enviarMensaje());
        btnEnviar.setEnabled(false);

        btnSalir = crearBotonAccion("Salir", C_RED, new Color(30, 33, 45));
        btnSalir.addActionListener(e -> cerrar());

        JPanel botones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        botones.setBackground(C_PANEL);
        botones.add(btnEnviar);
        botones.add(btnSalir);

        panel.add(campoEntrada, BorderLayout.CENTER);
        panel.add(botones, BorderLayout.EAST);
        return panel;
    }

    private JButton crearBotonAccion(String texto, Color fg, Color bg) {
        JButton btn = new JButton(texto);
        btn.setFont(F_BOLD);
        btn.setForeground(fg);
        btn.setBackground(bg);
        btn.setFocusPainted(false);
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(fg.darker(), 1),
                BorderFactory.createEmptyBorder(7, 18, 7, 18)));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    // Dialogo de conexión con validación
    private void mostrarDialogoConexion() {
        JDialog dlg = new JDialog(this, "Conectar al chat", true);
        dlg.setResizable(false);
        dlg.getContentPane().setBackground(C_PANEL);

        JPanel content = new JPanel(new GridBagLayout());
        content.setBackground(C_PANEL);
        content.setBorder(BorderFactory.createEmptyBorder(24, 32, 24, 32));

        GridBagConstraints gc = new GridBagConstraints();
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.insets = new Insets(4, 4, 4, 4);

        // Título
        JLabel titulo = new JLabel("Conectar al servidor");
        titulo.setFont(new Font("Consolas", Font.BOLD, 16));
        titulo.setForeground(C_ACCENT);
        gc.gridx = 0;
        gc.gridy = 0;
        gc.gridwidth = 2;
        content.add(titulo, gc);

        // Host
        gc.gridy = 1;
        gc.gridwidth = 1;
        content.add(crearLabel("Host:"), gc);
        JTextField txtHost = crearCampoLogin(HOST, 15);
        gc.gridx = 1;
        content.add(txtHost, gc);

        // Puerto
        gc.gridx = 0;
        gc.gridy = 2;
        content.add(crearLabel("Puerto:"), gc);
        JTextField txtPuerto = crearCampoLogin(String.valueOf(PUERTO), 15);
        // Solo dígitos en puerto
        aplicarFiltroNumerico(txtPuerto, 5);
        gc.gridx = 1;
        content.add(txtPuerto, gc);

        // Nombre
        gc.gridx = 0;
        gc.gridy = 3;
        content.add(crearLabel("Usuario:"), gc);
        JTextField txtNombreLogin = crearCampoLogin("", 15);
        aplicarFiltroNombre(txtNombreLogin);
        gc.gridx = 1;
        content.add(txtNombreLogin, gc);

        // Hint
        JLabel hint = new JLabel("3-16 chars, sin espacios ni caracteres especiales");
        hint.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        hint.setForeground(C_GRAY);
        gc.gridx = 0;
        gc.gridy = 4;
        gc.gridwidth = 2;
        content.add(hint, gc);

        // Error
        JLabel lblErr = new JLabel(" ");
        lblErr.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        lblErr.setForeground(C_RED);
        gc.gridy = 5;
        content.add(lblErr, gc);

        // Botones
        JPanel bots = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        bots.setBackground(C_PANEL);
        JButton btnConectar = crearBotonAccion("Conectar", C_GREEN, C_PANEL);
        JButton btnCancelar = crearBotonAccion("Cancelar", C_GRAY, C_PANEL);
        bots.add(btnCancelar);
        bots.add(btnConectar);
        gc.gridy = 6;
        content.add(bots, gc);

        // ── Validación y acción Conectar ──
        btnConectar.addActionListener(e -> {
            String nombre = txtNombreLogin.getText().trim();
            String host = txtHost.getText().trim();
            String puertoStr = txtPuerto.getText().trim();

            String err = validarNombreUsuario(nombre);
            if (err != null) {
                lblErr.setText("⚠ " + err);
                return;
            }
            if (host.isEmpty()) {
                lblErr.setText("⚠ Ingrese un host.");
                return;
            }
            int puerto;
            try {
                puerto = Integer.parseInt(puertoStr);
            } catch (NumberFormatException ex) {
                lblErr.setText("⚠ Puerto inválido.");
                return;
            }

            lblErr.setText("Conectando...");
            lblErr.setForeground(C_YELLOW);
            btnConectar.setEnabled(false);

            String finalHost = host;
            int finalPuerto = puerto;
            new Thread(() -> {
                try {
                    conectar(finalHost, finalPuerto, nombre);
                    SwingUtilities.invokeLater(dlg::dispose);
                } catch (IOException ex) {
                    SwingUtilities.invokeLater(() -> {
                        lblErr.setForeground(C_RED);
                        lblErr.setText("⚠ " + ex.getMessage());
                        btnConectar.setEnabled(true);
                    });
                }
            }).start();
        });

        btnCancelar.addActionListener(e -> System.exit(0));

        // Enter en el campo nombre también conecta
        txtNombreLogin.addActionListener(e -> btnConectar.doClick());

        dlg.setContentPane(content);
        dlg.pack();
        dlg.setLocationRelativeTo(this);
        dlg.setVisible(true);
    }

    // Validacion de nombre
    private String validarNombreUsuario(String nombre) {
        if (nombre.isEmpty()) return "El nombre de usuario no puede estar vacío.";
        if (nombre.length() < 3) return "Mínimo 3 caracteres.";
        if (nombre.length() > 16) return "Máximo 16 caracteres.";
        if (!nombre.matches("[a-zA-Z0-9_]+")) return "Solo letras, números y guión bajo.";
        if (nombre.matches("^[0-9]+")) return "No puede empezar solo con números.";
        return null;
    }

    // Filtro de nombre en campo
    private void aplicarFiltroNombre(JTextField tf) {
        ((AbstractDocument) tf.getDocument()).setDocumentFilter(new DocumentFilter() {
            @Override
            public void insertString(FilterBypass fb, int offset, String string,
                                     AttributeSet attr) throws BadLocationException {
                if (string == null) return;
                String filtrado = string.replaceAll("[^a-zA-Z0-9_]", "");
                int actual = fb.getDocument().getLength();
                if (actual + filtrado.length() > 16)
                    filtrado = filtrado.substring(0, 16 - actual);
                super.insertString(fb, offset, filtrado, attr);
            }

            @Override
            public void replace(FilterBypass fb, int offset, int length, String text,
                                AttributeSet attrs) throws BadLocationException {
                if (text == null) text = "";
                String filtrado = text.replaceAll("[^a-zA-Z0-9_]", "");
                int actual = fb.getDocument().getLength() - length;
                if (actual + filtrado.length() > 16)
                    filtrado = filtrado.substring(0, Math.max(0, 16 - actual));
                super.replace(fb, offset, length, filtrado, attrs);
            }
        });
    }

    // Filtro numérico
    private void aplicarFiltroNumerico(JTextField tf, int max) {
        ((AbstractDocument) tf.getDocument()).setDocumentFilter(new DocumentFilter() {
            @Override
            public void insertString(FilterBypass fb, int offset, String s,
                                     AttributeSet a) throws BadLocationException {
                if (s == null) return;
                String f = s.replaceAll("[^0-9]", "");
                int actual = fb.getDocument().getLength();
                if (actual + f.length() > max) f = f.substring(0, max - actual);
                super.insertString(fb, offset, f, a);
            }

            @Override
            public void replace(FilterBypass fb, int offset, int len, String text,
                                AttributeSet a) throws BadLocationException {
                if (text == null) text = "";
                String f = text.replaceAll("[^0-9]", "");
                int actual = fb.getDocument().getLength() - len;
                if (actual + f.length() > max) f = f.substring(0, Math.max(0, max - actual));
                super.replace(fb, offset, len, f, a);
            }
        });
    }

    // Helpers para login
    private JLabel crearLabel(String texto) {
        JLabel l = new JLabel(texto);
        l.setFont(F_UI);
        l.setForeground(C_WHITE);
        return l;
    }

    private JTextField crearCampoLogin(String defecto, int cols) {
        JTextField tf = new JTextField(defecto, cols);
        tf.setFont(F_MONO);
        tf.setBackground(C_INPUT_BG);
        tf.setForeground(C_WHITE);
        tf.setCaretColor(C_ACCENT);
        tf.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(C_BORDER, 1),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));
        return tf;
    }

    // Conexión
    private void conectar(String host, int puerto, String nombreDeseado) throws IOException {
        socket = new Socket(host, puerto);
        entrada = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        salida = new PrintWriter(socket.getOutputStream(), true);
        conectado = true;

        // El servidor pide el nombre: leer ese prompt y responder
        String prompt = entrada.readLine(); // "Ingrese su nombre de usuario:"
        salida.println(nombreDeseado);

        miNombre = nombreDeseado;

        SwingUtilities.invokeLater(() -> {
            setTitle("Chat — " + miNombre);
            labelNombre.setText(miNombre);
            labelEstado.setText("● conectado");
            labelEstado.setForeground(C_GREEN);
            campoEntrada.setEnabled(true);
            btnEnviar.setEnabled(true);
            campoEntrada.requestFocus();
        });

        // Hilo receptor
        Thread receptor = new Thread(() -> {
            try {
                String linea;
                while ((linea = entrada.readLine()) != null) {
                    procesarMensajeRecibido(linea);
                }
            } catch (IOException e) {
                if (conectado) mostrarMensaje("— Conexión cerrada —", estiloError);
            } finally {
                desconectarUI();
            }
        });
        receptor.setDaemon(true);
        receptor.start();
    }

    // Procesar mensaje entrante
    private void procesarMensajeRecibido(String linea) {
        Style estilo;
        String timestamp = "[" + LocalTime.now().format(TIMEFMT) + "] ";

        if (linea.startsWith("(privado)")) {
            estilo = estiloPrivado;
            // Notificación visual si la ventana no tiene foco
            if (!isFocused()) {
                setTitle("🔔 " + getTitle().replaceAll("^🔔 ", ""));
            }
        } else if (linea.startsWith("SERVIDOR:") || linea.startsWith("╔") ||
                linea.startsWith("║") || linea.startsWith("╚") ||
                linea.startsWith("┌") || linea.startsWith("│") ||
                linea.startsWith("└")) {
            estilo = estiloServidor;
            timestamp = "";
        } else if (linea.startsWith("***")) {
            estilo = estiloSistema;
        } else if (linea.startsWith("---")) {
            estilo = estiloServidor;
            timestamp = "";
        } else if (linea.startsWith(miNombre + ":")) {
            estilo = estiloPropio;
        } else {
            estilo = estiloNormal;
        }

        mostrarMensaje(timestamp + linea, estilo);
    }

    // Mostrar en el area
    private void mostrarMensaje(String texto, Style estilo) {
        SwingUtilities.invokeLater(() -> {
            try {
                docMensajes.insertString(docMensajes.getLength(), texto + "\n", estilo);
                areaMensajes.setCaretPosition(docMensajes.getLength());
            } catch (BadLocationException ignored) {}
        });
    }

    //Enviar mensaje
    private void enviarMensaje() {
        if (!conectado) return;
        String texto = campoEntrada.getText().trim();
        if (texto.isEmpty()) return;

        // Guardar en historial local
        historialLista.add(texto);
        if (historialLista.size() > 50) historialLista.remove(0);
        historialIdx = historialLista.size();

        salida.println(texto);
        campoEntrada.setText("");

        if (texto.equalsIgnoreCase("SALIR")) {
            conectado = false;
        }
    }

    private void ejecutarCmdRapido(String cmd) {
        if (!conectado) return;
        switch (cmd) {
            case "ALL": {
                String msg = JOptionPane.showInputDialog(this,
                        "Mensaje para todos:", "Mensaje global", JOptionPane.PLAIN_MESSAGE);
                if (msg != null && !msg.isBlank())
                    enviarDirecto("ALL " + msg);
                break;
            }
            case "LIST":
            case "TIME":
            case "HISTORY":
            case "HELP":
            case "BACK":
                enviarDirecto(cmd);
                break;
            case "AWAY": {
                String motivo = JOptionPane.showInputDialog(this,
                        "Motivo de ausencia:", "AWAY", JOptionPane.PLAIN_MESSAGE);
                if (motivo != null)
                    enviarDirecto("AWAY " + (motivo.isBlank() ? "ausente" : motivo));
                break;
            }
        }
        campoEntrada.requestFocus();
    }

    private void enviarDirecto(String cmd) {
        campoEntrada.setText(cmd);
        enviarMensaje();
    }

    // Historial de comandos
    private void navegarHistorial(int dir) {
        if (historialLista.isEmpty()) return;
        historialIdx = Math.max(0, Math.min(historialLista.size(), historialIdx + dir));
        if (historialIdx < historialLista.size())
            campoEntrada.setText(historialLista.get(historialIdx));
        else
            campoEntrada.setText("");
    }

    // Cerrar
    private void cerrar() {
        int r = JOptionPane.showConfirmDialog(this,
                "¿Desconectarse y cerrar?", "Salir", JOptionPane.YES_NO_OPTION);
        if (r != JOptionPane.YES_OPTION) return;

        if (conectado && salida != null) {
            conectado = false;
            salida.println("SALIR");
        }
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
        dispose();
        System.exit(0);
    }

    private void desconectarUI() {
        conectado = false;
        SwingUtilities.invokeLater(() -> {
            labelEstado.setText("● desconectado");
            labelEstado.setForeground(C_RED);
            campoEntrada.setEnabled(false);
            btnEnviar.setEnabled(false);
            setTitle("Chat — desconectado");
        });
    }

    // MAIN

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

        // Forzar dark mode en Windows/Linux
        UIManager.put("Panel.background",       C_PANEL);
        UIManager.put("OptionPane.background",  C_PANEL);
        UIManager.put("OptionPane.messageForeground", C_WHITE);

        SwingUtilities.invokeLater(() -> new Cliente().setVisible(true));
    }
}


