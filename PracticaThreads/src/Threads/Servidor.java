package Threads;

import java.io.*;
import java.net.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** — Servidor de Chat Multihilo —
 *
 * Este servidor permite múltiples clientes conectarse simultáneamente
 * mediante sockets. Cada cliente es manejado por un hilo independiente.
 *
 * Funcionalidades principales:
 *  - Chat global
 *  - Mensajes privados
 *  - Lista de usuarios conectados
 *  - Estados (away / disponible)
 *  - Historial de mensajes
 *  - Cambio de nombre (nick)
 *  - Calculadora de expresiones
 *
 * Manejo de concurrencia:
 *  - Se utiliza ConcurrentHashMap para clientes
 *  - Métodos sincronizados para historial**/

public class Servidor {

    static final int PUERTO = 5005; // Puerto donde escucha el servidor
    static final int MAX_HISTORIAL = 20; // Máximo de mensajes guardados en el historial

    // Mapa de clientes conectados (nombre → handler)
    static final Map<String, ClienteHandler> clientes   = new ConcurrentHashMap<>();

    // Cola circular para el historial global
    static final Deque<String> historial  = new ArrayDeque<>();
    static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm:ss"); // Formato de hora para logs

    // main --> inicia el servidor y acepta conexiones
    public static void main(String[] args) {
        System.out.println("╔══════════════════════════════════╗");
        System.out.println("║   SERVIDOR CHAT  — puerto " + PUERTO + "   ║");
        System.out.println("╚══════════════════════════════════╝\n");

        try (ServerSocket ss = new ServerSocket(PUERTO)) {
            while (true) {
                Socket s = ss.accept();
                log("Nueva conexión: " + s.getInetAddress().getHostAddress());
                new Thread(new ClienteHandler(s)).start();
            }
        } catch (IOException e) {
            System.err.println("[ERROR] Servidor: " + e.getMessage());
        }
    }

    // ── Historial ──────────────────────────────────────────────────────────
    // Agrega un mensaje al historial
    static synchronized void agregarHistorial(String msg) {
        String entry = "[" + LocalDateTime.now().format(FMT) + "] " + msg;
        historial.addLast(entry);
        if (historial.size() > MAX_HISTORIAL) historial.removeFirst(); // Mantiene el tamaño máximo (20)
    }

    // Devuelve una copia del historial
    static synchronized List<String> getHistorial() {
        return new ArrayList<>(historial);
    }

    // ── Broadcast ─────────────────────────────────────────────────────────
    // Envía un mensaje a todos los clientes
    static void broadcast(String msg) {
        agregarHistorial(msg);
        for (ClienteHandler c : clientes.values()) c.enviar(msg);
    }

    // Envía un mensaje a todos los clientes excepto a uno
    static void broadcastExcepto(String msg, String excluir) {
        agregarHistorial(msg);
        for (Map.Entry<String, ClienteHandler> e : clientes.entrySet())
            if (!e.getKey().equals(excluir)) e.getValue().enviar(msg);
    }

    static void log(String msg) {
        System.out.println("[" + LocalDateTime.now().format(FMT) + "] " + msg);
    } // Log del servidor

    // ── Clase Cliente Handler  ─────────────────────────────────────────────────────────
    /**
     * Clase que maneja la comunicación con un cliente.
     * Cada instancia corre en su propio hilo.
     */
    static class ClienteHandler implements Runnable {

        private final Socket socket;
        private BufferedReader entrada;
        private PrintWriter salida;

        String  nombre; // nombre de usuario

        private String estadoAway   = null;   // estado: null = disponible / !null = ausente
        private final LocalDateTime conectadoEn = LocalDateTime.now(); // momento de conexión

        ClienteHandler(Socket socket) { this.socket = socket; }

        void enviar(String msg) { if (salida != null) salida.println(msg); } // envía mensajes al cliente

        // Metodo principal del hilo run()
        @Override
        public void run() {
            try {
                entrada = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                salida  = new PrintWriter(socket.getOutputStream(), true);

                // ── Registro de nombre ──────────────────────────────────
                enviar("SERVIDOR: Ingrese su nombre de usuario:");
                String nombreBase = entrada.readLine();
                if (nombreBase == null) return;

                nombre = generarNombreUnico(nombreBase.trim());
                clientes.put(nombre, this);

                // ── Bienvenida + historial ──────────────────────────────
                enviar("SERVIDOR: ¡Bienvenido, " + nombre + "!");
                enviarHistorial();
                enviarMenu();

                broadcast("*** " + nombre + " se unió al chat ***");
                log(nombre + " conectado. Usuarios: " + clientes.size());

                // ── Loop principal ──────────────────────────────────────
                String input;
                while ((input = entrada.readLine()) != null) {
                    if (input.equalsIgnoreCase("SALIR")) {
                        enviar("SERVIDOR: ¡Hasta luego!");
                        break;
                    }
                    procesarComando(input.trim());
                }
            } catch (IOException e) {
                log("Error con cliente " + nombre + ": " + e.getMessage());
            } finally {
                desconectar();
            }
        }

        // ── Procesamiento de comandos ────────────────────────────────────
        private void procesarComando(String comando) { // comando = input
            if (comando.isEmpty()) return;

            if (comando.startsWith("ALL ")) {
                String msg = comando.substring(4); // imprime el mensaje desde el indice cuatro, o sea ALL <_____>
                broadcast(nombre + ": " + msg);

            } else if (comando.startsWith("MSG ") || comando.startsWith("WHISPER ")) {
                int espacio = comando.indexOf(' '); // almacena el índice del primer espacio: MSG_....
                String resto = comando.substring(espacio + 1); // obtiene el resto del mensaje, eliminando MSG_
                String[] partes = resto.split(" ", 2); // Separa el destinatario del mensaje en sí
                if (partes.length < 2) { enviar("Uso: MSG <usuario> <mensaje>"); return; }
                enviarPrivado(partes[0], partes[1]); // envía destinatario, mensaje

            } else if (comando.equalsIgnoreCase("LIST")) {
                StringBuilder sb = new StringBuilder("Conectados (" + clientes.size() + "): "); // Cantidad de usuarios conectados
                for (Map.Entry<String, ClienteHandler> e : clientes.entrySet()) {
                    sb.append(e.getKey()); // obtiene el nombre del usuario
                    if (e.getValue().estadoAway != null) sb.append(" [ausente]"); // marca si está ausente
                    sb.append(", ");
                }
                enviar(sb.toString().replaceAll(", $", "")); // elimina la última coma y envía el string final

            } else if (comando.equalsIgnoreCase("TIME")) {
                enviar("SERVIDOR: " + LocalDateTime.now().format(
                        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")));

            } else if (comando.startsWith("CALC ")) {
                String expr = comando.substring(5); // obtiene la expresión a calcular
                String resultado = evaluarExpresion(expr);
                enviar("CALC: " + expr + " = " + resultado);
                broadcast(nombre + " calculó: " + expr + " = " + resultado);

            } else if (comando.startsWith("NICK ")) {
                cambiarNombre(comando.substring(5).trim());

            } else if (comando.startsWith("WHO ")) {
                mostrarInfo(comando.substring(4).trim());

            } else if (comando.startsWith("AWAY")) {
                String motivo = comando.length() > 5 ? comando.substring(5) : "ausente";
                estadoAway = motivo;
                broadcast("*** " + nombre + " está ausente: " + motivo + " ***");

            } else if (comando.equalsIgnoreCase("BACK")) {
                estadoAway = null;
                broadcast("*** " + nombre + " está de vuelta ***");

            } else if (comando.equalsIgnoreCase("HISTORY")) {
                enviarHistorial();

            } else if (comando.equalsIgnoreCase("HELP")) {
                enviarMenu();

            } else {
                enviar("Comando no reconocido. Escribí HELP para ver los comandos.");
            }
        }

        // ── Mensaje Privado ──────────────────────────────────────────────────────
        private void enviarPrivado(String destino, String msg) {
            ClienteHandler destinatario = clientes.get(destino);
            if (destinatario == null) { enviar("Usuario no encontrado: " + destino); return; }

            // Aviso de away si aplica
            if (destinatario.estadoAway != null)
                enviar("Nota: " + destino + " está ausente (" + destinatario.estadoAway + ")");

            destinatario.enviar("(privado) " + nombre + " → " + destino + ": " + msg);
            enviar("(privado) " + nombre + " → " + destino + ": " + msg);
        }

        // ── NICK ─────────────────────────────────────────────────────────
        private void cambiarNombre(String nuevoBase) {
            if (nuevoBase.isEmpty()) { enviar("Uso: NICK <nuevo_nombre>"); return; }
            String nuevo = generarNombreUnico(nuevoBase);
            clientes.remove(nombre);
            String viejo = nombre;
            nombre = nuevo;
            clientes.put(nombre, this);
            broadcast("*** " + viejo + " ahora se llama " + nombre + " ***");
        }

        // ── WHO ──────────────────────────────────────────────────────────
        private void mostrarInfo(String usuario) {
            ClienteHandler c = clientes.get(usuario);
            if (c == null) { enviar("Usuario no encontrado: " + usuario); return; }
            enviar("INFO " + usuario + ": conectado desde " +
                    c.conectadoEn.format(DateTimeFormatter.ofPattern("HH:mm:ss")) +
                    (c.estadoAway != null ? "  [ausente: " + c.estadoAway + "]" : "  [disponible]"));
        }

        // ── Historial ────────────────────────────────────────────────────
        private void enviarHistorial() {
            List<String> h = getHistorial();
            if (h.isEmpty()) { enviar("--- Sin historial aún ---"); return; }
            enviar("--- Últimos " + h.size() + " mensajes ---");
            h.forEach(this::enviar);
            enviar("--- Fin del historial ---");
        }

        // ── Calculadora ────────────────────
        private String evaluarExpresion(String expr) {
            try {
                double r = new ExprParser(expr.replaceAll(" ", "")).parse();
                // Mostrar entero si no tiene decimales
                if (r == Math.floor(r) && !Double.isInfinite(r))
                    return String.valueOf((long) r);
                return String.format("%.4f", r).replaceAll("0+$", "").replaceAll("\\.$", "");
            } catch (Exception e) {
                return "Error: expresión inválida";
            }
        }

        // ── Nombre único ─────────────────────────────────────────────────
        private String generarNombreUnico(String base) {
            String f = base; int i = 1;
            while (clientes.containsKey(f)) f = base + i++;
            return f;
        }

        // ── Desconexión ──────────────────────────────────────────────────
        private void desconectar() {
            if (nombre != null) {
                clientes.remove(nombre);
                broadcastExcepto("*** " + nombre + " abandonó el chat ***", nombre);
                log(nombre + " desconectado. Usuarios restantes: " + clientes.size());
            }
            try { socket.close(); } catch (IOException ignored) {}
        }

        // ── Menú ─────────────────────────────────────────────────────────
        private void enviarMenu() {
            enviar("┌─── COMANDOS ────────────────────────────────────────┐");
            enviar("│ ALL <msg>            → mensaje a todos              │");
            enviar("│ MSG <user> <msg>     → mensaje privado              │");
            enviar("│ LIST                 → usuarios conectados          │");
            enviar("│ WHO <user>           → info de un usuario           │");
            enviar("│ NICK <nuevo>         → cambiar tu nombre            │");
            enviar("│ AWAY [motivo]        → marcar como ausente          │");
            enviar("│ BACK                 → volver de ausente            │");
            enviar("│ CALC <expr>          → calcular expresión           │");
            enviar("│ TIME                 → hora del servidor            │");
            enviar("│ HISTORY              → últimos mensajes             │");
            enviar("│ SALIR                → desconectarse                │");
            enviar("└─────────────────────────────────────────────────────┘");
        }
    }

    // ── Parser de expresiones con paréntesis: +, -, *, /, ^ ─────────────────────────────────────────────────────────
    static class ExprParser {
        private final String expr;
        private int pos = 0;

        ExprParser(String expr) { this.expr = expr; }

        double parse() { double v = expr(); if (pos < expr.length()) throw new RuntimeException(); return v; }

        private double expr() {
            double v = term();
            while (pos < expr.length() && (expr.charAt(pos) == '+' || expr.charAt(pos) == '-')) {
                char op = expr.charAt(pos++);
                v = op == '+' ? v + term() : v - term();
            }
            return v;
        }

        private double term() {
            double v = power();
            while (pos < expr.length() && (expr.charAt(pos) == '*' || expr.charAt(pos) == '/')) {
                char op = expr.charAt(pos++);
                double d = power();
                if (op == '/' && d == 0) throw new ArithmeticException("div/0");
                v = op == '*' ? v * d : v / d;
            }
            return v;
        }

        private double power() {
            double v = atom();
            if (pos < expr.length() && expr.charAt(pos) == '^') { pos++; v = Math.pow(v, atom()); }
            return v;
        }

        private double atom() {
            if (pos < expr.length() && expr.charAt(pos) == '(') {
                pos++; double v = expr(); if (pos < expr.length() && expr.charAt(pos) == ')') pos++;
                return v;
            }
            if (pos < expr.length() && expr.charAt(pos) == '-') { pos++; return -atom(); }
            int start = pos;
            while (pos < expr.length() && (Character.isDigit(expr.charAt(pos)) || expr.charAt(pos) == '.')) pos++;
            return Double.parseDouble(expr.substring(start, pos));
        }
    }
}