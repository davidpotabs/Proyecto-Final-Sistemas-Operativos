import java.awt.Color;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Representación de una tarea/proceso en la simulación.
 * Tiempo en "ticks".
 */
public class Task {
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);

    public final int id;
    public final String name;
    public final int arrivalTick; // cuando se creó
    public final int burstTicks; // duración total en ticks (ráfaga original)
    private int remainingTicks;
    public final int memoryRequired; // unidades arbitrarias
    public ProcessState state;
    public final Color color;

    // métricas
    public int startTick = -1;   // primer tick en ejecución
    public int finishTick = -1;
    public int waitingTicks = 0; // total tiempo en READY
    public int cpuTicksUsed = 0; // ticks efectivamente usados en CPU

    /**
     * Constructor que recibe color explícito.
     */
    public Task(String name, int arrivalTick, int burstTicks, int memoryRequired, Color color) {
        this.id = NEXT_ID.getAndIncrement();
        this.name = name;
        this.arrivalTick = arrivalTick;
        this.burstTicks = burstTicks;
        this.remainingTicks = burstTicks;
        this.memoryRequired = memoryRequired;
        this.state = ProcessState.NEW;
        this.color = (color != null) ? color : Utils.pickColor(this.id);
    }

    /**
     * Compatibilidad: constructor antiguo (elige color automático).
     */
    public Task(String name, int arrivalTick, int burstTicks, int memoryRequired) {
        this(name, arrivalTick, burstTicks, memoryRequired, Utils.pickColor(NEXT_ID.get()));
    }

    public int getRemaining() {
        return remainingTicks;
    }

    public boolean isFinished() {
        return remainingTicks <= 0;
    }

    /**
     * Ejecuta 1 tick de CPU en la tarea.
     */
    public void executeOneTick(int tick) {
        if (startTick == -1) {
            startTick = tick;
        }
        if (remainingTicks > 0) {
            remainingTicks--;
            cpuTicksUsed++;
            if (remainingTicks == 0) {
                finishTick = tick + 1; // termina al final de este tick
            }
        }
    }

    public void addWaitingTick() {
        waitingTicks++;
    }

    public int getTurnaround() {
        if (finishTick == -1) return -1;
        return finishTick - arrivalTick;
    }

    public int getResponseTime() {
        if (startTick == -1) return -1;
        return startTick - arrivalTick;
    }

    @Override
    public String toString() {
        return String.format("[%d] %s (rem=%d)", id, name, remainingTicks);
    }

    /** Resetea el contador de IDs (para usar en reset de simulación). */
    public static void resetIdCounter() {
        NEXT_ID.set(1);
    }
}