import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Controlador central que maneja la simulación:
 * - reloj de ticks
 * - lista global de tareas
 * - processors
 * - scheduler
 * - memoria
 *
 * Soporta cambio dinámico del tickMillis (velocidad) reiniciando el scheduler de ticks.
 */
public class SimulationController {
    private final Scheduler scheduler;
    private final List<Task> allTasks = Collections.synchronizedList(new ArrayList<>());
    private final List<Processor> processors = new ArrayList<>();
    private final List<Thread> processorThreads = new ArrayList<>();
    private final MemoryManager memoryManager = new MemoryManager(1000); // unidades

    // Gantt data: una lista por procesador de segmentos ejecutados
    private final List<List<GanttEntry>> ganttPerProcessor = new ArrayList<>();

    private volatile boolean running = false; // si simulación en marcha
    private volatile int currentTick = 0;
    private ScheduledExecutorService tickExecutor;
    private volatile int tickMillis = 100; // ms por tick (puede cambiar en tiempo real)

    private final SimulatorUI ui; // referencia a la UI para actualizaciones

    public SimulationController(Scheduler scheduler, SimulatorUI ui) {
        this.scheduler = scheduler;
        this.ui = ui;
    }

    public int getTickMillis() {
        return tickMillis;
    }

    public int getCurrentTick() {
        return currentTick;
    }

    public boolean isRunning() {
        return running;
    }

    /**
     * Crea n procesadores y arranca sus hilos.
     */
    public void startProcessors(int n, int quantumTicks) {
        stopProcessors(); // parar si había
        processors.clear();
        processorThreads.clear();

        // preparar estructura Gantt para n CPUs
        synchronized (ganttPerProcessor) {
            ganttPerProcessor.clear();
            for (int i = 0; i < n; i++) {
                ganttPerProcessor.add(new ArrayList<>());
            }
        }

        for (int i = 0; i < n; i++) {
            Processor p = new Processor(i, scheduler, this, quantumTicks);
            processors.add(p);
            Thread t = new Thread(p, "CPU-" + i);
            t.start();
            processorThreads.add(t);
        }
    }

    public void stopProcessors() {
        for (Processor p : processors) {
            p.stop();
        }
        for (Thread t : processorThreads) {
            t.interrupt();
        }
        processors.clear();
        processorThreads.clear();
    }

    /**
     * Inicia el reloj de la simulación.
     * Si ya hay un executor creado lo reutiliza.
     */
    public synchronized void startSimulation(int tickMillis) {
        // preferimos usar el tickMillis actual o el que se pasa para inicializar
        setTickMillis(tickMillis);
        if (tickExecutor == null || tickExecutor.isShutdown()) {
            createTickExecutor();
        }
        running = true;
    }

    /**
     * Crea (o recrea) el executor de ticks usando el valor actual tickMillis.
     * Mantiene el estado de "running" tal como esté (no lo modifica aquí).
     */
    private synchronized void createTickExecutor() {
        if (tickExecutor != null && !tickExecutor.isShutdown()) {
            tickExecutor.shutdownNow();
        }
        tickExecutor = Executors.newSingleThreadScheduledExecutor();
        tickExecutor.scheduleAtFixedRate(() -> {
            try {
                if (running) {
                    currentTick++;
                    // cada tick actualiza métricas de espera de tareas en READY
                    for (Task t : getReadyTasksSnapshot()) {
                        t.addWaitingTick();
                    }
                    ui.onTickUpdated(currentTick);
                }
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        }, 0, Math.max(1, tickMillis), TimeUnit.MILLISECONDS);
    }

    /**
     * Cambia la velocidad (ms por tick) en tiempo real.
     * Si el executor de ticks está activo se reinicia para aplicar la nueva frecuencia.
     */
    public synchronized void setTickMillis(int newTickMillis) {
        if (newTickMillis < 1) newTickMillis = 1;
        this.tickMillis = newTickMillis;
        // si el executor existe y está corriendo, recrearlo con la nueva frecuencia
        if (tickExecutor != null && !tickExecutor.isShutdown()) {
            createTickExecutor();
        }
    }

    public void pauseSimulation() {
        running = false;
    }

    public void resumeSimulation() {
        running = true;
    }

    public synchronized void stopSimulation() {
        running = false;
        if (tickExecutor != null) {
            tickExecutor.shutdownNow();
            tickExecutor = null;
        }
        stopProcessors();
    }

    /**
     * Resetea el estado de la simulación (reutilizable).
     */
    public void reset() {
        // detener todo
        stopSimulation();
        // reiniciar contador de ticks y estructuras
        currentTick = 0;
        allTasks.clear();
        // limpiar Gantt
        synchronized (ganttPerProcessor) {
            ganttPerProcessor.clear();
        }
        // limpiar scheduler ready queue
        scheduler.clear();
        // reset memoria
        memoryManager.reset();
        // resetear IDs de tasks
        Task.resetIdCounter();
        // notificar UI
        ui.onReset();
    }

    public List<Task> getAllTasksSnapshot() {
        synchronized (allTasks) {
            return new ArrayList<>(allTasks);
        }
    }

    public List<Task> getReadyTasksSnapshot() {
        return scheduler.getReadyTasks();
    }

    /**
     * Crea una tarea usando un color elegido por el usuario.
     * Devuelve true si fue creada y añadida a la cola READY; false si no hubo memoria.
     */
    public boolean createTask(String name, int burstTicks, int memoryRequired, Color color) {
        int tick = currentTick;
        Task t = new Task(name, tick, burstTicks, memoryRequired, color);
        // simplificada: asignar memoria si posible
        boolean memOk = memoryManager.allocateForTask(t);
        if (!memOk) {
            ui.log("No hay memoria disponible para la tarea " + t.name + " (rechazada).");
            return false;
        }
        allTasks.add(t);
        scheduler.addTask(t);
        ui.onTaskCreated(t);
        return true;
    }

    // llamada compatibilidad si se llama sin color (elige automático)
    public boolean createTask(String name, int burstTicks, int memoryRequired) {
        return createTask(name, burstTicks, memoryRequired, Utils.pickColor(1));
    }

    // llamadas desde Processor
    public void onTaskExecutedOneTick(Task t, int processorId) {
        // registrar tick en Gantt
        recordExecutionTick(processorId, t);
        ui.onTaskUpdated(t, processorId);
    }

    public void onTaskTerminated(Task t, int processorId) {
        memoryManager.freeTaskMemory(t);
        ui.onTaskTerminated(t, processorId);
        // verificar si todas las tareas han terminado -> pausar automáticamente
        checkAndAutoPauseIfDone();
    }

    public void onTaskPreempted(Task t, int processorId) {
        ui.onTaskPreempted(t, processorId);
        checkAndAutoPauseIfDone();
    }

    public void processorIdleTick(int processorId) {
        ui.onProcessorIdle(processorId);
        checkAndAutoPauseIfDone();
    }

    public MemoryManager getMemoryManager() {
        return memoryManager;
    }

    // utilities
    public int getProcessorsCount() {
        return processors.size();
    }

    /**
     * Devuelve snapshot de las tareas actualmente asignadas a cada procesador.
     * La lista puede contener nulls si CPU está idle.
     */
    public List<Task> getProcessorTasksSnapshot() {
        List<Task> res = new ArrayList<>();
        synchronized (processors) {
            for (Processor p : processors) {
                res.add(p.currentTask);
            }
        }
        return res;
    }

    /**
     * Registro por tick en Gantt.
     * Si el último segmento del procesador corresponde a la misma tarea, alarga su duración;
     * sino, añade un nuevo segmento empezando en currentTick.
     */
    public void recordExecutionTick(int processorId, Task t) {
        if (t == null) return;
        synchronized (ganttPerProcessor) {
            // asegurar tamaño
            while (ganttPerProcessor.size() <= processorId) {
                ganttPerProcessor.add(new ArrayList<>());
            }
            List<GanttEntry> list = ganttPerProcessor.get(processorId);
            if (list.isEmpty()) {
                list.add(new GanttEntry(t.id, t.name, t.color, currentTick, 1));
            } else {
                GanttEntry last = list.get(list.size() - 1);
                if (last.taskId == t.id) {
                    last.length++;
                } else {
                    list.add(new GanttEntry(t.id, t.name, t.color, currentTick, 1));
                }
            }
        }
    }

    /**
     * Devuelve snapshot inmutable de los datos de Gantt para pintar en UI.
     */
    public List<List<GanttEntry>> getGanttSnapshot() {
        synchronized (ganttPerProcessor) {
            List<List<GanttEntry>> copy = new ArrayList<>();
            for (List<GanttEntry> list : ganttPerProcessor) {
                List<GanttEntry> sub = new ArrayList<>();
                for (GanttEntry e : list) {
                    sub.add(new GanttEntry(e.taskId, e.taskName, e.color, e.startTick, e.length));
                }
                copy.add(sub);
            }
            return copy;
        }
    }

    // Verifica si todas las tareas creadas han terminado; si es así pausa la simulación y avisa a la UI.
    private void checkAndAutoPauseIfDone() {
        boolean anyNotFinished = false;
        synchronized (allTasks) {
            if (allTasks.isEmpty()) return; // nada que comprobar
            for (Task t : allTasks) {
                if (!t.isFinished()) {
                    anyNotFinished = true;
                    break;
                }
            }
        }
        // además comprobamos si la cola de READY está vacía (no quedan tareas por ejecutar)
        List<Task> ready = getReadyTasksSnapshot();
        if (!ready.isEmpty()) anyNotFinished = true;

        if (!anyNotFinished) {
            // pausar la simulación (no detener procesadores, solo detener ticks y hacer que processors vean isRunning()==false)
            running = false;
            ui.log("Todas las tareas han finalizado. Simulación pausada automáticamente.");
            ui.onSimulationAutoPaused();
        }
    }

    // Clase interna para representar segmentos del Gantt
    public static class GanttEntry {
        public final int taskId;
        public final String taskName;
        public final java.awt.Color color;
        public final int startTick;
        public int length; // en ticks

        public GanttEntry(int taskId, String taskName, java.awt.Color color, int startTick, int length) {
            this.taskId = taskId;
            this.taskName = taskName;
            this.color = color;
            this.startTick = startTick;
            this.length = length;
        }
    }
}