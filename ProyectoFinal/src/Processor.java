public class Processor implements Runnable {
//Atrib
    private final int id;
    private final Scheduler scheduler;
    private final SimulationController controller;
    private final int quantumTicks;
    private volatile boolean running = true;

    public volatile Task currentTask = null;

    public Processor(int id, Scheduler scheduler, SimulationController controller, int quantumTicks) {
        this.id = id;
        this.scheduler = scheduler;
        this.controller = controller;
        this.quantumTicks = quantumTicks;
    }
//Stop
    public void stop() {
        running = false;
    }

    @Override
    public void run() {
        while (running) {
            try {
                if (!controller.isRunning()) {// Pausa
                    Thread.sleep(50);
                    continue;
                }
                
                currentTask = scheduler.getNextTask(id);//Obt New task
                if (currentTask == null) {
                    controller.processorIdleTick(id);
                    Thread.sleep(controller.getTickMillis());//sleep
                    continue;
                }
                
                int ran = 0;
                while (ran < quantumTicks && !currentTask.isFinished()) {//Agotado
                    while (!controller.isRunning()) {
                        Thread.sleep(50);
                    }
                    int tick = controller.getCurrentTick();//Ticks ej
                    currentTask.executeOneTick(tick);
                    controller.onTaskExecutedOneTick(currentTask, id);
                    ran++;
                    Thread.sleep(controller.getTickMillis());
                }
            
                if (currentTask.isFinished()) {
                    currentTask.state = ProcessState.TERMINATED;//Terminacion Quantum
                    controller.onTaskTerminated(currentTask, id);
                    currentTask = null;
                } else {

                    scheduler.requeueTask(currentTask);//Premtivo regresa
                    controller.onTaskPreempted(currentTask, id);
                    currentTask = null;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        }
    }
}