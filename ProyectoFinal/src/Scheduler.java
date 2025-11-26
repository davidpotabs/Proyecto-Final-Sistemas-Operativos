import java.util.List;

public interface Scheduler {
    void addTask(Task t);
    
    Task getNextTask(int processorId);

    void requeueTask(Task t); //Devuelve una tarea preemptada
    
    List<Task> getReadyTasks();//Return
    
    void clear();
    String getName();
}