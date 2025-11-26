import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

//Implementación de Round Robin x Quantum
public class RoundRobinScheduler implements Scheduler {
    private final Deque<Task> readyQueue = new ArrayDeque<>();
    private final Object lock = new Object();

    @Override
    public void addTask(Task t) {
        synchronized (lock) {
            t.state = ProcessState.READY;
            readyQueue.addLast(t);//New task
        }
    }

    @Override
    public Task getNextTask(int processorId) {
        synchronized (lock) {
            Task t = readyQueue.pollFirst();//Next Cpus
            if (t != null) {
                t.state = ProcessState.RUNNING;
            }
            return t;
        }
    }

    @Override
    public void requeueTask(Task t) {
        synchronized (lock) {
            if (!t.isFinished()) {//Regresar
                t.state = ProcessState.READY;
                readyQueue.addLast(t);
            }
        }
    }

    @Override
    public List<Task> getReadyTasks() {
        synchronized (lock) {//Tarea
            return Collections.unmodifiableList(new ArrayList<>(readyQueue));//Devolver
        }
    }

    @Override
    public void clear() {//Clear
        synchronized (lock) {
            readyQueue.clear();
        }
    }

    @Override
    public String getName() {
        return "Round Robin";
    }
}