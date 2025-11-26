import javax.swing.*;
import javax.swing.border.TitledBorder;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.BadLocationException;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.text.DecimalFormat;
import java.util.List;

/**
 * Interfaz Swing mejorada con slider para controlar velocidad, selección de color al crear procesos,
 * Gantt que etiqueta ticks automáticamente y panel gráfico de memoria debajo del Gantt.
 *
 * Actualizaciones:
 * - Al resetear la simulación se vacían listas, tabla, Gantt, memoria y los IDs vuelven a empezar desde 1.
 * - Al crear un proceso que no cabe en memoria se muestra un aviso emergente.
 */
public class SimulatorUI extends JFrame {
    // logPane reemplaza al antiguo JTextArea
    private final JTextPane logPane = new JTextPane();
    private final DefaultListModel<String> readyListModel = new DefaultListModel<>();
    private final DefaultListModel<String> terminatedListModel = new DefaultListModel<>();
    private final JLabel tickLabel = new JLabel("Tick: 0");
    private final JLabel cpuUsageLabel = new JLabel("CPU usage: 0.0%");
    private final JTable metricsTable;
    private final DefaultTableModel metricsModel;

    private SimulationController controller;
    private Scheduler scheduler;

    private int defaultQuantum = 4; // ticks
    private int processorsCount = 2;
    private int tickMillis = 100;

    // Gantt panel central
    private final GanttPanel ganttPanel;
    // Memory panel under Gantt
    private final MemoryPanel memoryPanel;

    // Slider y label
    private final JSlider speedSlider;
    private final JLabel speedLabel;

    public SimulatorUI() {
        super("SOSim - Simulación Sistemas Operativos (Swing) - Gantt + Memoria");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1200, 900);
        setLocationRelativeTo(null);

        scheduler = new RoundRobinScheduler();
        controller = new SimulationController(scheduler, this);

        // Top control panel
        JPanel control = new JPanel();
        control.setLayout(new FlowLayout(FlowLayout.LEFT));
        JButton btnStart = new JButton("Iniciar");
        JButton btnPause = new JButton("Pausa/Resume");
        JButton btnReset = new JButton("Reset");
        JButton btnCreate = new JButton("Agregar Proceso (Ctrl+N)");
        JLabel lblRafaga = new JLabel("Ráfaga:");
        JTextField rafagaField = new JTextField("4", 3);
        JLabel lblQuantum = new JLabel("Quantum:");
        JTextField quantumField = new JTextField(String.valueOf(defaultQuantum), 3);
        JLabel lblProcs = new JLabel("CPUs:");
        JTextField procsField = new JTextField(String.valueOf(processorsCount), 2);

        // Slider de velocidad: valor = ms por tick (menor = más rápido)
        speedSlider = new JSlider(JSlider.HORIZONTAL, 20, 1000, tickMillis);
        speedSlider.setMajorTickSpacing(240);
        speedSlider.setMinorTickSpacing(20);
        speedSlider.setPaintTicks(true);
        speedSlider.setPaintLabels(true);
        speedLabel = new JLabel("Velocidad: " + tickMillis + " ms/tick");
        speedLabel.setPreferredSize(new Dimension(160, 20));

        // CPU usage label grande
        cpuUsageLabel.setFont(cpuUsageLabel.getFont().deriveFont(Font.BOLD, 18f));
        tickLabel.setFont(tickLabel.getFont().deriveFont(Font.PLAIN, 14f));

        control.add(lblRafaga);
        control.add(rafagaField);
        control.add(new JSeparator(SwingConstants.VERTICAL));
        control.add(lblQuantum);
        control.add(quantumField);
        control.add(lblProcs);
        control.add(procsField);
        control.add(btnCreate);
        control.add(btnStart);
        control.add(btnPause);
        control.add(btnReset);
        control.add(new JSeparator(SwingConstants.VERTICAL));
        control.add(speedLabel);
        control.add(speedSlider);
        control.add(new JSeparator(SwingConstants.VERTICAL));
        control.add(tickLabel);
        control.add(cpuUsageLabel);

        // Left panel with queues
        JPanel left = new JPanel(new BorderLayout());
        left.setBorder(new TitledBorder("Lista Procesos (READY)"));
        JList<String> readyList = new JList<>(readyListModel);
        left.add(new JScrollPane(readyList), BorderLayout.CENTER);
        left.setPreferredSize(new Dimension(260, 0));

        // Right panel with terminated
        JPanel right = new JPanel(new BorderLayout());
        right.setBorder(new TitledBorder("Terminados"));
        JList<String> termList = new JList<>(terminatedListModel);
        right.add(new JScrollPane(termList), BorderLayout.CENTER);
        right.setPreferredSize(new Dimension(260, 0));

        // Center: Gantt panel grande + Memory panel debajo
        ganttPanel = new GanttPanel(controller);
        memoryPanel = new MemoryPanel(controller);
        JPanel centerWrapper = new JPanel(new BorderLayout());
        centerWrapper.setBorder(new TitledBorder("Diagrama Gantt por CPU"));
        centerWrapper.add(ganttPanel, BorderLayout.CENTER);
        centerWrapper.add(memoryPanel, BorderLayout.SOUTH);

        // Bottom: metrics and log
        metricsModel = new DefaultTableModel(new Object[]{"ID", "Nombre", "Ráfaga", "Inicio", "Fin", "Espera", "Retorno"}, 0);
        metricsTable = new JTable(metricsModel);
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(new JScrollPane(metricsTable), BorderLayout.CENTER);

        // Preparar logPane
        logPane.setEditable(false);
        JScrollPane logScroll = new JScrollPane(logPane);
        logScroll.setPreferredSize(new Dimension(0, 120));
        bottom.add(logScroll, BorderLayout.SOUTH);
        bottom.setPreferredSize(new Dimension(0, 220));

        // Layout main
        JSplitPane horizontal = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, centerWrapper);
        horizontal.setResizeWeight(0.2);
        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, horizontal, right);
        mainSplit.setResizeWeight(0.8);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(control, BorderLayout.NORTH);
        getContentPane().add(mainSplit, BorderLayout.CENTER);
        getContentPane().add(bottom, BorderLayout.SOUTH);

        // Listeners
        btnCreate.addActionListener(e -> openCreateDialog());

        btnStart.addActionListener(e -> {
            try {
                defaultQuantum = Integer.parseInt(quantumField.getText().trim());
                processorsCount = Integer.parseInt(procsField.getText().trim());
                if (processorsCount <= 0) processorsCount = 2;
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Quantum y CPUs deben ser números válidos.");
                return;
            }
            controller.startProcessors(processorsCount, defaultQuantum);
            controller.startSimulation(tickMillis);
            log("Simulación iniciada. Quantum=" + defaultQuantum + " CPUs=" + processorsCount);
            ganttPanel.repaint();
            memoryPanel.repaint();
        });

        btnPause.addActionListener(e -> {
            if (controller.isRunning()) {
                controller.pauseSimulation();
                log("Simulación pausada");
            } else {
                controller.resumeSimulation();
                log("Simulación reanudada");
            }
        });

        btnReset.addActionListener(e -> {
            // limpiar UI + controller.reset()
            controller.reset();
            readyListModel.clear();
            terminatedListModel.clear();
            metricsModel.setRowCount(0);
            // forzar repaint de vistas
            ganttPanel.repaint();
            memoryPanel.repaint();
            log("Simulación reiniciada (IDs reiniciadas, Gantt desde 0, memoria reset)");
        });

        // Slider listener: actualizar velocidad en tiempo real
        speedSlider.addChangeListener(new ChangeListener() {
            @Override
            public void stateChanged(ChangeEvent e) {
                int v = speedSlider.getValue();
                tickMillis = v;
                speedLabel.setText("Velocidad: " + v + " ms/tick");
                controller.setTickMillis(v);
            }
        });

        // Keyboard shortcut Ctrl+N para crear -> abre mismo diálogo
        KeyStroke ks = KeyStroke.getKeyStroke(KeyEvent.VK_N, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx());
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(ks, "newTask");
        getRootPane().getActionMap().put("newTask", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                openCreateDialog();
            }
        });

        // Window close: ensure controller stops threads
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                controller.stopSimulation();
                super.windowClosing(e);
            }
        });

        // pequeño timer para refrescar el Gantt y memoria periódicamente (suaviza visual)
        new Timer(200, e -> {
            ganttPanel.repaint();
            memoryPanel.repaint();
            updateCpuUsage();
        }).start();
    }

    /**
     * Abre un diálogo donde el usuario puede elegir nombre, ráfaga, memoria y color.
     */
    private void openCreateDialog() {
        JTextField nameField = new JTextField("P" + (metricsModel.getRowCount() + 1));
        JTextField burstField = new JTextField("10");
        JTextField memField = new JTextField("50");
        // color selector button
        Color defaultColor = Utils.pickColor(metricsModel.getRowCount() + 1);
        JButton colorBtn = new JButton();
        colorBtn.setBackground(defaultColor);
        colorBtn.setPreferredSize(new Dimension(40, 20));
        colorBtn.addActionListener(e -> {
            Color chosen = JColorChooser.showDialog(SimulatorUI.this, "Elige color del proceso", colorBtn.getBackground());
            if (chosen != null) {
                colorBtn.setBackground(chosen);
            }
        });

        JPanel panel = new JPanel(new GridLayout(0, 2));
        panel.add(new JLabel("Nombre:"));
        panel.add(nameField);
        panel.add(new JLabel("Ráfaga (ticks):"));
        panel.add(burstField);
        panel.add(new JLabel("Memoria requerida:"));
        panel.add(memField);
        panel.add(new JLabel("Color:"));
        panel.add(colorBtn);

        int result = JOptionPane.showConfirmDialog(this, panel, "Crear proceso", JOptionPane.OK_CANCEL_OPTION);
        if (result == JOptionPane.OK_OPTION) {
            try {
                String name = nameField.getText().trim();
                int burst = Integer.parseInt(burstField.getText().trim());
                int mem = Integer.parseInt(memField.getText().trim());
                if (burst <= 0) burst = 1;
                Color chosenColor = colorBtn.getBackground();
                boolean ok = controller.createTask(name, burst, mem, chosenColor);
                if (!ok) {
                    // mostrar aviso cuando no hay memoria
                    JOptionPane.showMessageDialog(this, "No hay memoria disponible para este proceso.", "Memoria insuficiente", JOptionPane.WARNING_MESSAGE);
                } else {
                    memoryPanel.repaint();
                }
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Valores inválidos.");
            }
        }
    }

    // Callbacks from controller -------------------------------------

    public void onTaskCreated(Task t) {
        SwingUtilities.invokeLater(() -> {
            readyListModel.addElement(t.toString());
            metricsModel.addRow(new Object[]{t.id, t.name, t.burstTicks, "-", "-", "-", "-"});
            // usar log con color: aparecerá un rectángulo coloreado antes del texto
            String msg = String.format("Entrada: Proceso creado: %s | ráfaga=%d | mem=%d", t.name, t.burstTicks, t.memoryRequired);
            log(msg, t.color);
            ganttPanel.repaint();
            memoryPanel.repaint();
            updateCpuUsage();
        });
    }

    public void onTaskUpdated(Task t, int processorId) {
        SwingUtilities.invokeLater(() -> {
            refreshReadyList();
            updateMetricsRow(t);
            tickLabel.setText("Tick: " + controller.getCurrentTick());
            ganttPanel.repaint();
            memoryPanel.repaint();
            updateCpuUsage();
        });
    }

    public void onTaskTerminated(Task t, int processorId) {
        SwingUtilities.invokeLater(() -> {
            terminatedListModel.addElement(t.toString());
            refreshReadyList();
            updateMetricsRow(t);
            String msg = String.format("Salida: Proceso terminado: %s | ráfaga_entrada=%d | retorno=%d", t.name, t.burstTicks, t.getTurnaround());
            log(msg, t.color);
            ganttPanel.repaint();
            memoryPanel.repaint();
            updateCpuUsage();
        });
    }

    public void onTaskPreempted(Task t, int processorId) {
        SwingUtilities.invokeLater(() -> {
            refreshReadyList();
            updateMetricsRow(t);
            log("Preempt: " + t.name + " (rem=" + t.getRemaining() + ")");
            ganttPanel.repaint();
            memoryPanel.repaint();
            updateCpuUsage();
        });
    }

    public void onProcessorIdle(int processorId) {
        SwingUtilities.invokeLater(() -> {
            tickLabel.setText("Tick: " + controller.getCurrentTick());
            ganttPanel.repaint();
            memoryPanel.repaint();
        });
    }

    public void onTickUpdated(int tick) {
        SwingUtilities.invokeLater(() -> {
            tickLabel.setText("Tick: " + tick);
            updateCpuUsage();
            updateMemoryView();
            ganttPanel.repaint();
            memoryPanel.repaint();
        });
    }

    public void onReset() {
        SwingUtilities.invokeLater(() -> {
            tickLabel.setText("Tick: 0");
            // limpiar el logPane
            logPane.setText("");
            cpuUsageLabel.setText("CPU usage: 0.0%");
            ganttPanel.repaint();
            memoryPanel.repaint();
        });
    }

    /**
     * Called by controller when it auto-pauses because all tasks finished.
     */
    public void onSimulationAutoPaused() {
        SwingUtilities.invokeLater(() -> {
            log("Simulación pausada automáticamente (todas las tareas finalizadas).");
            tickLabel.setText("Tick: " + controller.getCurrentTick() + " (finalizado)");
            updateCpuUsage();
            ganttPanel.repaint();
            memoryPanel.repaint();
        });
    }

    private void refreshReadyList() {
        readyListModel.clear();
        for (Task t : controller.getReadyTasksSnapshot()) {
            readyListModel.addElement(t.toString());
        }
    }

    private void updateMetricsRow(Task t) {
        // buscar fila por ID y actualizar
        for (int r = 0; r < metricsModel.getRowCount(); r++) {
            Object idObj = metricsModel.getValueAt(r, 0);
            if (idObj instanceof Integer && ((Integer) idObj) == t.id) {
                metricsModel.setValueAt(t.burstTicks, r, 2);
                metricsModel.setValueAt(t.startTick == -1 ? "-" : t.startTick, r, 3);
                metricsModel.setValueAt(t.finishTick == -1 ? "-" : t.finishTick, r, 4);
                metricsModel.setValueAt(t.waitingTicks, r, 5);
                metricsModel.setValueAt(t.getTurnaround() == -1 ? "-" : t.getTurnaround(), r, 6);
                return;
            }
        }
    }

    private void updateMemoryView() {
        StringBuilder sb = new StringBuilder();
        sb.append("Memoria: ");
        List<MemoryManager.MemBlock> blocks = controller.getMemoryManager().getSnapshot();
        for (MemoryManager.MemBlock b : blocks) {
            sb.append(String.format("[%s:%d] ", b.free ? "free" : "T" + b.taskId, b.size));
        }
        log(sb.toString());
    }

    /**
     * Añade una línea al log sin color.
     */
    public void log(String msg) {
        SwingUtilities.invokeLater(() -> {
            try {
                javax.swing.text.StyledDocument doc = logPane.getStyledDocument();
                doc.insertString(doc.getLength(), msg + "\n", null);
                logPane.setCaretPosition(doc.getLength());
            } catch (BadLocationException ex) {
                ex.printStackTrace();
            }
        });
    }

    /**
     * Añade una línea al log con un pequeño rectángulo coloreado al inicio.
     */
    public void log(String msg, Color color) {
        SwingUtilities.invokeLater(() -> {
            try {
                javax.swing.text.StyledDocument doc = logPane.getStyledDocument();
                // crear icono de color pequeño
                ImageIcon icon = createColorIcon(color, 14, 14);
                logPane.setCaretPosition(doc.getLength());
                logPane.insertIcon(icon);
                doc.insertString(doc.getLength(), " " + msg + "\n", null);
                logPane.setCaretPosition(doc.getLength());
            } catch (BadLocationException ex) {
                ex.printStackTrace();
            }
        });
    }

    // Crea un ImageIcon que es un rectángulo relleno del color dado, con borde oscuro.
    private ImageIcon createColorIcon(Color color, int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color != null ? color : Color.GRAY);
        g.fillRect(0, 0, w, h);
        g.setColor(Color.DARK_GRAY);
        g.drawRect(0, 0, w - 1, h - 1);
        g.dispose();
        return new ImageIcon(img);
    }

    public void logWithTimestamp(String msg) {
        log(String.format("[%d] %s", controller.getCurrentTick(), msg));
    }

    // Calcula y actualiza el uso de CPU total (mostrado grande)
    private void updateCpuUsage() {
        List<Task> all = controller.getAllTasksSnapshot();
        int sumCpu = 0;
        for (Task t : all) {
            sumCpu += t.cpuTicksUsed;
        }
        int procs = Math.max(1, controller.getProcessorsCount());
        int ticks = controller.getCurrentTick();
        double usage = 0.0;
        if (ticks > 0) {
            usage = (sumCpu * 100.0) / (procs * ticks);
        }
        DecimalFormat df = new DecimalFormat("#0.0");
        cpuUsageLabel.setText("CPU usage: " + df.format(usage) + "%");
    }

    // INNER CLASS: panel Gantt que pinta por CPU (etiquetas adaptativas)
    private static class GanttPanel extends JPanel {
        private final SimulationController controller;
        private static final int ROW_HEIGHT = 40;
        private static final int LEFT_MARGIN = 60;
        private static final int TOP_MARGIN = 20;
        private static final int TRACK_GAP = 10;
        private int visibleWindowTicks = 120; // cuantos ticks mostrar horizontalmente
        private final int desiredLabelStep = 4; // preferimos etiquetar cada 4 ticks

        public GanttPanel(SimulationController controller) {
            this.controller = controller;
            setBackground(Color.WHITE);
            setPreferredSize(new Dimension(800, 400));
            setBorder(new TitledBorder("Gantt"));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int procCount = controller.getProcessorsCount();
            int width = getWidth();
            int height = getHeight();

            // determinar rango de ticks a mostrar (ventana hacia atrás desde currentTick)
            int currentTick = controller.getCurrentTick();
            int endTick = Math.max(currentTick, visibleWindowTicks);
            int startTick = Math.max(0, endTick - visibleWindowTicks);
            // asegurar que 0 esté incluido cuando la simulación inicia
            if (currentTick < visibleWindowTicks) startTick = 0;

            int ticksRange = endTick - startTick;
            if (ticksRange <= 0) ticksRange = 1;
            double pxPerTick = (double) (width - LEFT_MARGIN - 20) / ticksRange;

            // dibujar eje de tiempo arriba: marcas para cada tick, etiquetas cada N (preferible 4)
            g.setColor(Color.BLACK);
            FontMetrics fm = g.getFontMetrics();

            // calcular paso de etiquetas evitando solapamiento
            int maxLabelWidth = fm.stringWidth(String.valueOf(endTick)); // ancho máximo posible
            int labelStep = desiredLabelStep;
            double pxPerDesiredStep = pxPerTick * labelStep;
            int minGap = maxLabelWidth + 6; // padding
            if (pxPerDesiredStep < minGap) {
                labelStep = Math.max(1, (int) Math.ceil((minGap) / pxPerTick));
            }

            // dibujar marcas menores para cada tick y marcas mayores/etiquetas cada labelStep
            for (int t = startTick; t <= endTick; t++) {
                int x = LEFT_MARGIN + (int) Math.round((t - startTick) * pxPerTick);
                int markTop = TOP_MARGIN - 6;
                int markBottom = TOP_MARGIN - 2;
                // marcas menores
                g.drawLine(x, markTop, x, markBottom);
                // etiqueta cada labelStep
                if ((t - startTick) % labelStep == 0) {
                    String s = String.valueOf(t);
                    int sw = fm.stringWidth(s);
                    // sólo dibujar etiqueta si cabe dentro del área de dibujo
                    if (x - sw / 2 >= LEFT_MARGIN - 20 && x + sw / 2 < width) {
                        g.drawString(s, x - sw / 2, TOP_MARGIN - 10);
                    }
                    // dibujar una marca más larga para tick etiquetado
                    g.drawLine(x, TOP_MARGIN - 8, x, TOP_MARGIN - 2);
                }
            }

            // obtener snapshot de Gantt
            List<List<SimulationController.GanttEntry>> gantt = controller.getGanttSnapshot();

            // dibujar cada procesador como una fila
            for (int i = 0; i < procCount; i++) {
                int y = TOP_MARGIN + i * (ROW_HEIGHT + TRACK_GAP) + 10;
                // fila background
                g.setColor(new Color(245, 245, 245));
                g.fillRect(LEFT_MARGIN, y - 6, width - LEFT_MARGIN - 20, ROW_HEIGHT - 8);
                // label CPU
                g.setColor(Color.BLACK);
                g.drawString("CPU " + i, 8, y + (ROW_HEIGHT / 2) - 6);

                // dibujar segmentos si existen
                if (i < gantt.size()) {
                    List<SimulationController.GanttEntry> list = gantt.get(i);
                    for (SimulationController.GanttEntry e : list) {
                        int segStart = e.startTick;
                        int segLen = e.length;
                        int segEnd = segStart + segLen;
                        // recortar a ventana visible
                        int drawStart = Math.max(segStart, startTick);
                        int drawEnd = Math.min(segEnd, endTick);
                        if (drawEnd <= drawStart) continue;
                        int x1 = LEFT_MARGIN + (int) Math.round((drawStart - startTick) * pxPerTick);
                        int x2 = LEFT_MARGIN + (int) Math.round((drawEnd - startTick) * pxPerTick);
                        int w = Math.max(1, x2 - x1);
                        // rect color
                        g.setColor(e.color != null ? e.color : Color.GRAY);
                        g.fillRect(x1, y - 4, w, ROW_HEIGHT - 16);
                        // border
                        g.setColor(Color.DARK_GRAY);
                        g.drawRect(x1, y - 4, w, ROW_HEIGHT - 16);
                        // label tarea si hay espacio
                        g.setClip(x1, y - 4, w, ROW_HEIGHT - 16);
                        g.setColor(Color.WHITE);
                        String label = e.taskName + " (" + e.taskId + ")";
                        int tw = fm.stringWidth(label);
                        if (tw + 6 < w) {
                            g.drawString(label, x1 + 4, y + (ROW_HEIGHT / 2) - 8);
                        }
                        g.setClip(null);
                    }
                }

                // línea separadora
                g.setColor(Color.LIGHT_GRAY);
                g.drawLine(LEFT_MARGIN, y + ROW_HEIGHT - 8, width - 20, y + ROW_HEIGHT - 8);
            }
        }
    }

    // INNER CLASS: panel que dibuja la memoria como bloques contiguos (barra horizontal)
    private static class MemoryPanel extends JPanel {
        private final SimulationController controller;
        private static final int HEIGHT = 80;
        private static final int MARGIN = 10;

        public MemoryPanel(SimulationController controller) {
            this.controller = controller;
            setPreferredSize(new Dimension(0, HEIGHT));
            setBackground(Color.WHITE);
            // habilitar tooltips dinámicos
            ToolTipManager.sharedInstance().registerComponent(this);
        }

        @Override
        public String getToolTipText(MouseEvent event) {
            List<MemoryManager.MemBlock> blocks = controller.getMemoryManager().getSnapshot();
            if (blocks.isEmpty()) return null;
            int total = controller.getMemoryManager().getTotal();

            int w = getWidth() - 2 * MARGIN;
            if (w <= 0) return null;
            int x = event.getX() - MARGIN;
            if (x < 0 || x > w) return null;
            double pxPerUnit = (double) w / total;
            int acc = 0;
            for (MemoryManager.MemBlock b : blocks) {
                int bw = Math.max(1, (int) Math.round(b.size * pxPerUnit));
                if (x >= acc && x < acc + bw) {
                    if (b.free) {
                        return String.format("Libre - Inicio=%d Tamaño=%d", b.start, b.size);
                    } else {
                        return String.format("T%d - Inicio=%d Tamaño=%d", b.taskId, b.start, b.size);
                    }
                }
                acc += bw;
            }
            return null;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            List<MemoryManager.MemBlock> blocks = controller.getMemoryManager().getSnapshot();
            int total = controller.getMemoryManager().getTotal();

            int width = getWidth();
            int height = getHeight();
            int barY = MARGIN;
            int barH = Math.max(30, height - 2 * MARGIN - 10);
            int w = width - 2 * MARGIN;
            if (w <= 0) return;
            double pxPerUnit = (double) w / total;

            // fondo
            g.setColor(new Color(250, 250, 250));
            g.fillRect(MARGIN, barY, w, barH);
            g.setColor(Color.GRAY);
            g.drawRect(MARGIN, barY, w, barH);

            int x = MARGIN;
            for (MemoryManager.MemBlock b : blocks) {
                int bw = Math.max(1, (int) Math.round(b.size * pxPerUnit));
                if (b.free) {
                    g.setColor(new Color(220, 220, 220));
                    g.fillRect(x, barY, bw, barH);
                    g.setColor(Color.DARK_GRAY);
                    g.drawRect(x, barY, bw, barH);
                } else {
                    // colorear con el color de la tarea si la conocemos
                    Color col = b.free ? new Color(220, 220, 220) : getColorForTask(controller, b.taskId);
                    g.setColor(col != null ? col : Color.GRAY);
                    g.fillRect(x, barY, bw, barH);
                    g.setColor(Color.DARK_GRAY);
                    g.drawRect(x, barY, bw, barH);
                    // intentar escribir el id si hay espacio
                    String label = "T" + b.taskId;
                    FontMetrics fm = g.getFontMetrics();
                    int tw = fm.stringWidth(label);
                    if (tw + 6 < bw) {
                        g.setColor(Color.WHITE);
                        g.drawString(label, x + 3, barY + (barH / 2) + fm.getAscent() / 2 - 2);
                    }
                }
                x += bw;
            }

            // leyenda textual: total/usado/libre
            int used = 0;
            for (MemoryManager.MemBlock b : blocks) {
                if (!b.free) used += b.size;
            }
            String legend = String.format("Memoria total=%d  Usada=%d  Libre=%d", total, used, total - used);
            g.setColor(Color.BLACK);
            g.drawString(legend, MARGIN, barY + barH + 16);
        }

        // Recupera color de la task por id (si existe)
        private Color getColorForTask(SimulationController controller, int taskId) {
            for (Task t : controller.getAllTasksSnapshot()) {
                if (t.id == taskId) return t.color;
            }
            return null;
        }
    }
}